package sk.ukf.pizzeria;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import sk.ukf.pizzeria.dto.CheckoutForm;
import sk.ukf.pizzeria.dto.OrderView;
import sk.ukf.pizzeria.entity.AppUser;
import sk.ukf.pizzeria.entity.OrderStatus;
import sk.ukf.pizzeria.entity.Pizza;
import sk.ukf.pizzeria.entity.PizzaSize;
import sk.ukf.pizzeria.entity.PizzaVariant;
import sk.ukf.pizzeria.entity.UserRole;
import sk.ukf.pizzeria.exception.OrderException;
import sk.ukf.pizzeria.repository.AppUserRepository;
import sk.ukf.pizzeria.repository.PizzaRepository;
import sk.ukf.pizzeria.repository.PizzaVariantRepository;
import sk.ukf.pizzeria.security.AppPrincipal;
import sk.ukf.pizzeria.service.CartService;
import sk.ukf.pizzeria.service.DeliveryService;
import sk.ukf.pizzeria.service.DiscountService;
import sk.ukf.pizzeria.service.OrderService;

/** Not transactional on purpose: two real transactions meet in the database, so the data is removed by hand. */
@SpringBootTest
class OrderConcurrencyTests {
    @Autowired private OrderService orders;
    @Autowired private CartService carts;
    @Autowired private DeliveryService deliveries;
    @Autowired private DiscountService discounts;
    @Autowired private AppUserRepository users;
    @Autowired private PizzaRepository pizzas;
    @Autowired private PizzaVariantRepository variants;
    @Autowired private TransactionTemplate transaction;
    @Autowired private JdbcTemplate jdbc;
    private final String key = UUID.randomUUID().toString();
    private AppUser customer;
    private AppUser other;
    private AppUser courier;
    private AppUser secondCourier;
    private Pizza pizza;
    private PizzaVariant small;
    private PizzaVariant large;

    @BeforeEach
    void setUp() throws Exception {
        customer = user("customer", UserRole.CUSTOMER);
        other = user("other", UserRole.CUSTOMER);
        courier = user("courier", UserRole.COURIER);
        secondCourier = user("courier2", UserRole.COURIER);
        pizza = new Pizza();
        pizza.setName("P " + key);
        pizza.setSlug("p-" + key);
        pizzas.saveAndFlush(pizza);
        small = variant(PizzaSize.SMALL, "7.00");
        large = variant(PizzaSize.LARGE, "9.25");
        addToCart(customer, small);
    }

    @AfterEach
    void cleanup() {
        String ids = "(select id from app_user where email like ?)";
        jdbc.update("delete from customer_order where user_id in " + ids, "%" + key + "%");
        jdbc.update("delete from discount_code where user_id in " + ids, "%" + key + "%");
        jdbc.update("delete from app_user where email like ?", "%" + key + "%");
        jdbc.update("delete from pizza where slug = ?", "p-" + key);
    }

    @Test
    void doubleClickCreatesOneOrder() throws Exception {
        CheckoutForm form = form(customer, null);
        Long[] first = new Long[1];
        Long second = race(() -> first[0] = place(customer, form), () -> place(customer, form)).get(20, TimeUnit.SECONDS);
        assertEquals(first[0], second);
        assertEquals(1, orderCount());
    }

    @Test
    void priceChangeOrRetirementDuringOrderIsNoticed() throws Exception {
        CheckoutForm form = form(customer, null);
        assertEquals(OrderService.CART_CHANGED, error(race(
            () -> jdbc.update("update pizza_variant set price = 8.00 where id = ?", small.getId()),
            () -> place(customer, form))));
        CheckoutForm confirmed = form(customer, null);
        assertEquals("Niektorá položka už nie je dostupná. Skontrolujte košík.", error(race(
            () -> jdbc.update("update pizza set active = false where id = ?", pizza.getId()),
            () -> place(customer, confirmed))));
        assertEquals(0, orderCount());
        assertEquals(1, as(customer, () -> carts.get(customer.getId())).items().size());
    }

    @Test
    void priceChangeWaitsForOrderAndDoesNotAffectIt() throws Exception {
        CheckoutForm form = form(customer, null);
        Long[] id = new Long[1];
        race(() -> id[0] = place(customer, form),
            () -> jdbc.update("update pizza_variant set price = 8.00 where id = ?", small.getId())).get(20, TimeUnit.SECONDS);
        OrderView order = as(customer, () -> orders.get(customer.getId(), id[0]));
        assertEquals(new BigDecimal("7.00"), order.items().getFirst().price());
        assertEquals("P " + key, order.items().getFirst().name());
    }

    @Test
    void priceChangesWithTheSameTotalStillNeedConfirmation() throws Exception {
        addToCart(customer, large);
        CheckoutForm form = form(customer, null);
        jdbc.update("update pizza_variant set price = 8.00 where id = ?", small.getId());
        jdbc.update("update pizza_variant set price = 8.25 where id = ?", large.getId());
        assertEquals(OrderService.CART_CHANGED,
            assertThrows(OrderException.class, () -> place(customer, form)).getMessage());
    }

    @Test
    void codeWorksOnceAndOnlyForItsOwner() throws Exception {
        jdbc.update("update pizza_variant set price = 7.25 where id = ?", small.getId());
        String code = code(customer);
        addToCart(other, small);
        assertThrows(OrderException.class, () -> place(other, form(other, code)));
        assertEquals(1, freeCodes(customer));

        Long id = place(customer, form(customer, code));
        OrderView order = as(customer, () -> orders.get(customer.getId(), id));
        assertEquals(new BigDecimal("7.25"), order.subtotal());
        assertEquals(new BigDecimal("0.73"), order.discount());
        assertEquals(new BigDecimal("6.52"), order.total());

        addToCart(customer, small);
        assertThrows(OrderException.class, () -> place(customer, form(customer, code)));
        assertEquals(1, orderCount());
    }

    @Test
    void twoTransactionsCannotTakeTheSameCode() throws Exception {
        String code = code(customer);
        Callable<Object> redeem = () -> as(customer,
            () -> transaction.execute(status -> discounts.redeem(customer.getId(), code)));
        assertEquals("Zľavový kód nie je platný alebo už bol použitý.", error(race(redeem, redeem)));
    }

    @Test
    void cancelReleasesTheCodeOnlyOnce() throws Exception {
        String code = code(customer);
        Long id = place(customer, form(customer, code));
        assertEquals(0, freeCodes(customer));
        Callable<Object> cancel = () -> as(customer, () -> { orders.cancel(customer.getId(), id); return null; });
        assertEquals("Objednávku už nie je možné zrušiť.", error(race(cancel, cancel)));
        assertEquals(1, freeCodes(customer));

        addToCart(customer, small);
        place(customer, form(customer, code));
        assertThrows(OrderException.class, cancel::call);
        assertEquals(0, freeCodes(customer));
    }

    @Test
    void cancelLosesAgainstTheCook() throws Exception {
        Long id = place(customer, form(customer, code(customer)));
        assertEquals("Objednávku už nie je možné zrušiť.", error(race(
            () -> jdbc.update("update customer_order set status = 'PREPARING' where id = ?", id),
            () -> as(customer, () -> { orders.cancel(customer.getId(), id); return null; }))));
        assertEquals(OrderStatus.PREPARING, as(customer, () -> orders.get(customer.getId(), id)).status());
        assertEquals(0, freeCodes(customer));
    }

    @Test
    void foreignOrderIsNotFound() throws Exception {
        Long id = place(customer, form(customer, null));
        assertNotFound(() -> as(other, () -> orders.get(other.getId(), id)));
        assertNotFound(() -> as(other, () -> { orders.cancel(other.getId(), id); return null; }));
        assertTrue(as(other, () -> orders.list(other.getId())).isEmpty());
    }

    @Test
    void onlyTheCourierWhoTookTheOrderDeliversItOnce() throws Exception {
        Long id = place(customer, form(customer, null));
        assertThrows(OrderException.class, () -> takeOver(courier, id));
        jdbc.update("update customer_order set status = 'READY' where id = ?", id);
        assertTrue(as(courier, () -> deliveries.ready(courier.getId())).stream().anyMatch(o -> o.id().equals(id)));

        assertEquals("Objednávka nie je pripravená alebo ju už prevzal iný kuriér.",
            error(race(() -> takeOver(courier, id), () -> takeOver(secondCourier, id))));
        assertEquals(id, as(courier, () -> deliveries.mine(courier.getId())).getFirst().id());
        assertTrue(as(secondCourier, () -> deliveries.mine(secondCourier.getId())).isEmpty());

        assertNotFound(() -> deliver(secondCourier, id));
        assertThrows(AccessDeniedException.class, () -> deliver(customer, id));
        assertThrows(AccessDeniedException.class,
            () -> as(secondCourier, () -> { deliveries.deliver(courier.getId(), id); return null; }));
        assertEquals(0, freeCodes(customer));

        assertEquals("Objednávka už nie je na ceste.",
            error(race(() -> deliver(courier, id), () -> deliver(courier, id))));
        var codes = as(customer, () -> discounts.options(customer.getId(), new BigDecimal("20.00")));
        assertEquals(1, codes.size());
        assertEquals(10, codes.getFirst().percent());
        assertEquals(new BigDecimal("18.00"), codes.getFirst().total());
        assertEquals(List.of("NEW", "OUT_FOR_DELIVERY", "DELIVERED"), jdbc.queryForList(
            "select new_status from order_status_history where order_id = ? order by id", String.class, id));
    }

    /** Runs the second action while the first is uncommitted and checks that it waits for the commit. */
    private <T> Future<T> race(Callable<?> first, Callable<T> second) {
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            return transaction.execute(status -> {
                try {
                    first.call();
                } catch (Exception ex) {
                    throw new IllegalStateException(ex);
                }
                Future<T> waiting = executor.submit(second);
                assertThrows(TimeoutException.class, () -> waiting.get(700, TimeUnit.MILLISECONDS));
                return waiting;
            });
        }
    }

    private static String error(Future<?> result) {
        ExecutionException failure = assertThrows(ExecutionException.class, () -> result.get(20, TimeUnit.SECONDS));
        return assertInstanceOf(OrderException.class, failure.getCause()).getMessage();
    }

    private static void assertNotFound(Callable<?> action) {
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ResponseStatusException.class, action::call).getStatusCode());
    }

    private static <T> T as(AppUser user, Callable<T> action) throws Exception {
        AppPrincipal principal = new AppPrincipal(user);
        SecurityContextHolder.getContext().setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()));
        try {
            return action.call();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private Long place(AppUser user, CheckoutForm form) throws Exception {
        return as(user, () -> orders.place(user.getId(), form));
    }

    private Object takeOver(AppUser user, Long id) throws Exception {
        return as(user, () -> { deliveries.takeOver(user.getId(), id); return null; });
    }

    private Object deliver(AppUser user, Long id) throws Exception {
        return as(user, () -> { deliveries.deliver(user.getId(), id); return null; });
    }

    private void addToCart(AppUser user, PizzaVariant variant) throws Exception {
        as(user, () -> { carts.add(user.getId(), variant.getId(), 1); return null; });
    }

    private CheckoutForm form(AppUser user, String code) throws Exception {
        CheckoutForm form = new CheckoutForm();
        form.setName("Jana");
        form.setEmail("jana@example.sk");
        form.setPhone("0911111111");
        form.setStreet("Hlavná 1");
        form.setCity("Nitra");
        form.setPostalCode("94901");
        form.setCheckoutToken(UUID.randomUUID().toString());
        form.setConfirmedCart(as(user, () -> carts.get(user.getId())).snapshot());
        form.setDiscountCode(code);
        return form;
    }

    private String code(AppUser owner) {
        String code = "T" + key.substring(0, 20);
        jdbc.update("insert into discount_code (code, percent, user_id) values (?, 10, ?)", code, owner.getId());
        return code;
    }

    private int freeCodes(AppUser owner) {
        return jdbc.queryForObject("select count(*) from discount_code where user_id = ? and used = false",
            Integer.class, owner.getId());
    }

    private int orderCount() {
        return jdbc.queryForObject("select count(*) from customer_order where user_id = ?", Integer.class, customer.getId());
    }

    private AppUser user(String name, UserRole role) {
        AppUser user = new AppUser();
        user.setFirstName("Test");
        user.setLastName(name);
        user.setEmail(name + "-" + key + "@example.sk");
        user.setPasswordHash("hash");
        user.setRole(role);
        return users.saveAndFlush(user);
    }

    private PizzaVariant variant(PizzaSize size, String price) {
        PizzaVariant variant = new PizzaVariant();
        variant.setPizza(pizza);
        variant.setSize(size);
        variant.setSizeLabel(size.name());
        variant.setDiameterCm((short) 30);
        variant.setPrice(new BigDecimal(price));
        return variants.saveAndFlush(variant);
    }
}
