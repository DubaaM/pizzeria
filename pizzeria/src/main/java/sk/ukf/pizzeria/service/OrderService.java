package sk.ukf.pizzeria.service;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import sk.ukf.pizzeria.dto.CheckoutForm;
import sk.ukf.pizzeria.dto.OrderView;
import sk.ukf.pizzeria.entity.AppUser;
import sk.ukf.pizzeria.entity.CartItem;
import sk.ukf.pizzeria.entity.CustomerOrder;
import sk.ukf.pizzeria.entity.OrderItem;
import sk.ukf.pizzeria.entity.OrderStatus;
import sk.ukf.pizzeria.entity.OrderStatusHistory;
import sk.ukf.pizzeria.entity.PizzaVariant;
import sk.ukf.pizzeria.repository.AppUserRepository;
import sk.ukf.pizzeria.repository.CartItemRepository;
import sk.ukf.pizzeria.repository.CustomerOrderRepository;
import sk.ukf.pizzeria.repository.OrderItemRepository;
import sk.ukf.pizzeria.repository.OrderStatusHistoryRepository;

@Service
@PreAuthorize("hasRole('CUSTOMER') and #userId == principal.id")
public class OrderService {
    private final AppUserRepository users;
    private final CartItemRepository cartItems;
    private final CustomerOrderRepository orders;
    private final OrderItemRepository orderItems;
    private final OrderStatusHistoryRepository history;

    public OrderService(AppUserRepository users, CartItemRepository cartItems, CustomerOrderRepository orders,
                        OrderItemRepository orderItems, OrderStatusHistoryRepository history) {
        this.users = users;
        this.cartItems = cartItems;
        this.orders = orders;
        this.orderItems = orderItems;
        this.history = history;
    }

    @Transactional
    public Long place(Long userId, CheckoutForm form) {
        AppUser user = users.findLockedByIdAndEnabledTrueAndDeletedAtIsNull(userId)
            .orElseThrow(OrderService::notFound);
        var existing = orders.findByCheckoutTokenAndUserId(form.getCheckoutToken(), userId);
        if (existing.isPresent()) return existing.get().getId();

        List<CartItem> cart = cartItems.findByCartUserIdOrderById(userId);
        if (cart.isEmpty()) throw new IllegalStateException("Košík je prázdny.");
        for (CartItem item : cart) {
            PizzaVariant variant = item.getPizzaVariant();
            if (!variant.getPizza().getActive() || variant.getPizza().getDeletedAt() != null
                    || variant.getPrice() == null || variant.getPrice().signum() <= 0
                    || item.getQuantity() == null || item.getQuantity() < 1 || item.getQuantity() > 20) {
                throw new IllegalStateException("Niektorá položka už nie je dostupná. Skontrolujte košík.");
            }
        }
        BigDecimal total = cart.stream().map(item -> item.getPizzaVariant().getPrice()
            .multiply(BigDecimal.valueOf(item.getQuantity()))).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (form.getExpectedTotal() == null || total.compareTo(form.getExpectedTotal()) != 0) {
            throw new IllegalStateException("Cena v košíku sa zmenila. Skontrolujte novú sumu a odošlite objednávku znova.");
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
        order.setSubtotal(total);
        order.setDiscountAmount(BigDecimal.ZERO);
        order.setTotalPrice(total);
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
            line.setLineTotal(variant.getPrice().multiply(BigDecimal.valueOf(item.getQuantity())));
            orderItems.save(line);
        }
        OrderStatusHistory entry = new OrderStatusHistory();
        entry.setOrder(order);
        entry.setNewStatus(OrderStatus.NEW.name());
        entry.setChangedBy(user);
        history.save(entry);
        cartItems.deleteAll(cart);
        return order.getId();
    }

    @Transactional(readOnly = true)
    public List<OrderView> list(Long userId) {
        return orders.findByUserIdAndDeletedAtIsNullOrderByIdDesc(userId).stream()
            .map(order -> view(order, List.of())).toList();
    }

    @Transactional(readOnly = true)
    public OrderView get(Long userId, Long id) {
        CustomerOrder order = orders.findByIdAndUserIdAndDeletedAtIsNull(id, userId).orElseThrow(OrderService::notFound);
        List<OrderView.Item> lines = orderItems.findByOrderIdOrderById(id).stream()
            .map(item -> new OrderView.Item(item.getPizzaName(), item.getSizeLabel(), item.getUnitPrice(),
                item.getQuantity(), item.getLineTotal())).toList();
        return view(order, lines);
    }

    private static OrderView view(CustomerOrder order, List<OrderView.Item> lines) {
        return new OrderView(order.getId(), order.getStatus(), order.getCreatedAt(), order.getTotalPrice(),
            order.getCustomerName(), order.getCustomerEmail(), order.getCustomerPhone(), order.getDeliveryStreet(),
            order.getDeliveryCity(), order.getDeliveryPostalCode(), order.getNote(), lines);
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
