package sk.ukf.pizzeria.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import sk.ukf.pizzeria.dto.CartView;
import sk.ukf.pizzeria.dto.CheckoutForm;
import sk.ukf.pizzeria.dto.OrderView;
import sk.ukf.pizzeria.entity.AppUser;
import sk.ukf.pizzeria.entity.CartItem;
import sk.ukf.pizzeria.entity.CustomerOrder;
import sk.ukf.pizzeria.entity.DiscountCode;
import sk.ukf.pizzeria.entity.OrderItem;
import sk.ukf.pizzeria.entity.OrderStatus;
import sk.ukf.pizzeria.entity.OrderStatusHistory;
import sk.ukf.pizzeria.entity.Pizza;
import sk.ukf.pizzeria.entity.PizzaVariant;
import sk.ukf.pizzeria.exception.OrderException;
import sk.ukf.pizzeria.repository.AppUserRepository;
import sk.ukf.pizzeria.repository.CartItemRepository;
import sk.ukf.pizzeria.repository.CartRepository;
import sk.ukf.pizzeria.repository.CustomerOrderRepository;
import sk.ukf.pizzeria.repository.OrderItemRepository;
import sk.ukf.pizzeria.repository.OrderStatusHistoryRepository;
import sk.ukf.pizzeria.repository.PizzaRepository;
import sk.ukf.pizzeria.repository.PizzaVariantRepository;

@Service
@PreAuthorize("hasRole('CUSTOMER') and #userId == principal.id")
public class OrderService {
    public static final String CART_CHANGED =
        "Košík alebo ceny sa zmenili. Skontrolujte novú sumu a odošlite objednávku znova.";
    private final AppUserRepository users;
    private final CartRepository carts;
    private final CartItemRepository cartItems;
    private final PizzaRepository pizzas;
    private final PizzaVariantRepository variants;
    private final CustomerOrderRepository orders;
    private final OrderItemRepository orderItems;
    private final OrderStatusHistoryRepository history;
    private final DiscountService discounts;

    public OrderService(AppUserRepository users, CartRepository carts, CartItemRepository cartItems,
                        PizzaRepository pizzas, PizzaVariantRepository variants, CustomerOrderRepository orders,
                        OrderItemRepository orderItems, OrderStatusHistoryRepository history,
                        DiscountService discounts) {
        this.users = users;
        this.carts = carts;
        this.cartItems = cartItems;
        this.pizzas = pizzas;
        this.variants = variants;
        this.orders = orders;
        this.orderItems = orderItems;
        this.history = history;
        this.discounts = discounts;
    }

    @Transactional
    public Long place(Long userId, CheckoutForm form) {
        AppUser user = users.findLockedByIdAndEnabledTrueAndDeletedAtIsNull(userId)
            .orElseThrow(OrderService::notFound);
        var existing = orders.findByCheckoutTokenAndUserId(form.getCheckoutToken(), userId);
        if (existing.isPresent()) return existing.get().getId();

        List<CartItem> cart = lockCart(userId);
        checkCart(cart, form.getConfirmedCart());
        BigDecimal subtotal = cart.stream().map(OrderService::lineTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        DiscountCode code = null;
        BigDecimal discount = BigDecimal.ZERO;
        if (form.getDiscountCode() != null && !form.getDiscountCode().isBlank()) {
            code = discounts.redeem(userId, form.getDiscountCode().strip());
            discount = DiscountService.amount(subtotal, code);
        }
        CustomerOrder order = new CustomerOrder();
        order.setUser(user);
        order.setCheckoutToken(form.getCheckoutToken());
        order.setCustomerName(form.getName().strip());
        order.setCustomerEmail(form.getEmail().strip());
        order.setCustomerPhone(form.getPhone().strip());
        order.setDeliveryStreet(form.getStreet().strip());
        order.setDeliveryCity(form.getCity().strip());
        order.setDeliveryPostalCode(form.getPostalCode().strip());
        order.setNote(form.getNote() == null || form.getNote().isBlank() ? null : form.getNote().strip());
        order.setDiscountCode(code);
        order.setSubtotal(subtotal);
        order.setDiscountAmount(discount);
        order.setTotalPrice(subtotal.subtract(discount));
        order = orders.save(order);
        for (CartItem item : cart) {
            PizzaVariant variant = item.getPizzaVariant();
            OrderItem line = new OrderItem();
            line.setOrder(order);
            line.setPizzaVariant(variant);
            line.setPizzaName(variant.getPizza().getName());
            line.setSizeLabel(variant.getSizeLabel());
            line.setUnitPrice(variant.getPrice());
            line.setQuantity(item.getQuantity());
            line.setLineTotal(lineTotal(item));
            orderItems.save(line);
        }
        history.save(OrderStatusHistory.of(order, null, OrderStatus.NEW, user));
        cartItems.deleteAll(cart);
        return order.getId();
    }

    @Transactional
    public void cancel(Long userId, Long id) {
        CustomerOrder order = orders.findByIdAndUserIdAndDeletedAtIsNull(id, userId).orElseThrow(OrderService::notFound);
        if (orders.cancel(id, userId) != 1) {
            throw new OrderException("Objednávku už nie je možné zrušiť.");
        }
        // Written before the code is released: it locks the user row, which place() also locks before the code.
        history.save(OrderStatusHistory.of(order, OrderStatus.NEW, OrderStatus.CANCELLED, order.getUser()));
        if (order.getDiscountCode() != null) discounts.release(userId, order.getDiscountCode().getId());
    }

    @Transactional(readOnly = true)
    public List<OrderView> list(Long userId) {
        return orders.findByUserIdAndDeletedAtIsNullOrderByIdDesc(userId).stream()
            .map(order -> OrderView.of(order, List.of())).toList();
    }

    @Transactional(readOnly = true)
    public OrderView get(Long userId, Long id) {
        CustomerOrder order = orders.findByIdAndUserIdAndDeletedAtIsNull(id, userId).orElseThrow(OrderService::notFound);
        List<OrderView.Item> lines = orderItems.findByOrderIdOrderById(id).stream()
            .map(item -> new OrderView.Item(item.getPizzaName(), item.getSizeLabel(), item.getUnitPrice(),
                item.getQuantity(), item.getLineTotal())).toList();
        return OrderView.of(order, lines);
    }

    /** Locks the cart, then its pizzas and prices, so nothing can change between the check and the save. */
    private List<CartItem> lockCart(Long userId) {
        if (carts.findLockedByUserId(userId).isEmpty()) return List.of();
        List<Long> pizzaIds = cartItems.findPizzaIds(userId);
        if (pizzaIds.isEmpty()) return List.of();
        pizzas.findAllForShare(pizzaIds);
        variants.findAllForShare(pizzaIds);
        return cartItems.findByCartUserIdOrderById(userId);
    }

    private static void checkCart(List<CartItem> cart, String confirmedCart) {
        if (cart.isEmpty()) throw new OrderException("Košík je prázdny.");
        String current = cart.stream().map(item -> CartView.snapshotLine(item.getId(), item.getQuantity(),
            item.getPizzaVariant().getPrice())).collect(Collectors.joining());
        if (!current.equals(confirmedCart)) throw new OrderException(CART_CHANGED);
        for (CartItem item : cart) {
            Pizza pizza = item.getPizzaVariant().getPizza();
            if (!pizza.getActive() || pizza.getDeletedAt() != null) {
                throw new OrderException("Niektorá položka už nie je dostupná. Skontrolujte košík.");
            }
        }
    }

    private static BigDecimal lineTotal(CartItem item) {
        return item.getPizzaVariant().getPrice().multiply(BigDecimal.valueOf(item.getQuantity()));
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
