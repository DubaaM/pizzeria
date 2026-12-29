package sk.ukf.pizzeria;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import sk.ukf.pizzeria.dto.CheckoutForm;
import sk.ukf.pizzeria.entity.AppUser;
import sk.ukf.pizzeria.entity.Cart;
import sk.ukf.pizzeria.entity.CartItem;
import sk.ukf.pizzeria.entity.CustomerOrder;
import sk.ukf.pizzeria.entity.OrderItem;
import sk.ukf.pizzeria.entity.OrderStatus;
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
import sk.ukf.pizzeria.service.DiscountService;
import sk.ukf.pizzeria.service.OrderService;

class OrderServiceTests {
    private final AppUserRepository users = Mockito.mock(AppUserRepository.class);
    private final CartItemRepository cartItems = Mockito.mock(CartItemRepository.class);
    private final CustomerOrderRepository orders = Mockito.mock(CustomerOrderRepository.class);
    private final OrderItemRepository orderItems = Mockito.mock(OrderItemRepository.class);
    private final OrderStatusHistoryRepository history = Mockito.mock(OrderStatusHistoryRepository.class);
    private final CartRepository carts = Mockito.mock(CartRepository.class);
    private final PizzaRepository pizzas = Mockito.mock(PizzaRepository.class);
    private final PizzaVariantRepository variants = Mockito.mock(PizzaVariantRepository.class);
    private final DiscountService discounts = Mockito.mock(DiscountService.class);
    private final OrderService service = new OrderService(users, carts, cartItems, pizzas, variants, orders,
        orderItems, history, discounts);
    private final AppUser user = new AppUser();
    private final Pizza pizza = new Pizza();
    private final PizzaVariant variant = new PizzaVariant();
    private final CartItem item = new CartItem();
    private final CheckoutForm form = new CheckoutForm();

    @BeforeEach
    void setUp() {
        form.setName("Jana");
        form.setEmail("jana@example.sk");
        form.setPhone("123");
        form.setStreet("Hlavná 1");
        form.setCity("Nitra");
        form.setPostalCode("94901");
        form.setCheckoutToken("653c4be7-03f2-4c64-98ba-954f258e63b9");
        form.setConfirmedCart("3:2:7.50;");
        pizza.setName("Margherita");
        variant.setPizza(pizza);
        variant.setPrice(new BigDecimal("7.50"));
        variant.setSizeLabel("Malá");
        ReflectionTestUtils.setField(item, "id", 3L);
        item.setPizzaVariant(variant);
        item.setQuantity(2);
        when(users.findLockedByIdAndEnabledTrueAndDeletedAtIsNull(1L)).thenReturn(Optional.of(user));
        when(carts.findLockedByUserId(1L)).thenReturn(Optional.of(new Cart()));
        when(cartItems.findPizzaIds(1L)).thenReturn(List.of(5L));
        when(cartItems.findByCartUserIdOrderById(1L)).thenReturn(List.of(item));
        when(orders.save(any(CustomerOrder.class))).thenAnswer(invocation -> {
            CustomerOrder order = invocation.getArgument(0);
            ReflectionTestUtils.setField(order, "id", 10L);
            return order;
        });
    }

    @Test
    void snapshotsServerPricesAndClearsCart() {
        assertEquals(10L, service.place(1L, form));
        var savedOrder = ArgumentCaptor.forClass(CustomerOrder.class);
        var savedLine = ArgumentCaptor.forClass(OrderItem.class);
        verify(orders).save(savedOrder.capture());
        verify(orderItems).save(savedLine.capture());
        assertEquals(new BigDecimal("15.00"), savedOrder.getValue().getTotalPrice());
        assertEquals(OrderStatus.NEW, savedOrder.getValue().getStatus());
        assertEquals("Margherita", savedLine.getValue().getPizzaName());
        assertEquals(new BigDecimal("7.50"), savedLine.getValue().getUnitPrice());
        assertEquals(new BigDecimal("15.00"), savedLine.getValue().getLineTotal());
        verify(history).save(any());
        verify(cartItems).deleteAll(List.of(item));
    }

    @Test
    void retryReturnsExistingOrderWithoutConsumingNewCart() {
        CustomerOrder existing = new CustomerOrder();
        ReflectionTestUtils.setField(existing, "id", 10L);
        when(orders.findByCheckoutTokenAndUserId(form.getCheckoutToken(), 1L)).thenReturn(Optional.of(existing));
        assertEquals(10L, service.place(1L, form));
        verify(cartItems, never()).deleteAll(any());
        verify(orders, never()).save(any());
    }

    @Test
    void rejectsEmptyOrUnavailableCartBeforeCreatingOrder() {
        when(cartItems.findByCartUserIdOrderById(1L)).thenReturn(List.of());
        assertThrows(OrderException.class, () -> service.place(1L, form));
        when(cartItems.findByCartUserIdOrderById(1L)).thenReturn(List.of(item));
        pizza.setActive(false);
        assertThrows(OrderException.class, () -> service.place(1L, form));
        verify(orders, never()).save(any());
        verify(cartItems, never()).deleteAll(any());
    }

    @Test
    void requiresConfirmationWhenPriceChanges() {
        form.setConfirmedCart("3:2:7.00;");
        assertThrows(OrderException.class, () -> service.place(1L, form));
        verify(orders, never()).save(any());
        verify(cartItems, never()).deleteAll(any());
    }

    @Test
    void detailRequiresMatchingCustomer() {
        assertThrows(ResponseStatusException.class, () -> service.get(1L, 10L));
        verify(orderItems, never()).findByOrderIdOrderById(any());
    }
}
