package sk.ukf.pizzeria;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import sk.ukf.pizzeria.entity.AppUser;
import sk.ukf.pizzeria.entity.Cart;
import sk.ukf.pizzeria.entity.CartItem;
import sk.ukf.pizzeria.entity.CustomerOrder;
import sk.ukf.pizzeria.entity.DiscountCode;
import sk.ukf.pizzeria.entity.Ingredient;
import sk.ukf.pizzeria.entity.IngredientType;
import sk.ukf.pizzeria.entity.Pizza;
import sk.ukf.pizzeria.entity.PizzaSize;
import sk.ukf.pizzeria.entity.PizzaVariant;
import sk.ukf.pizzeria.entity.OrderItem;
import sk.ukf.pizzeria.entity.OrderStatus;
import sk.ukf.pizzeria.entity.OrderStatusHistory;
import sk.ukf.pizzeria.entity.Tag;
import sk.ukf.pizzeria.entity.UserRole;
import sk.ukf.pizzeria.repository.AppUserRepository;
import sk.ukf.pizzeria.repository.CartRepository;
import sk.ukf.pizzeria.repository.CartItemRepository;
import sk.ukf.pizzeria.repository.CustomerOrderRepository;
import sk.ukf.pizzeria.repository.DiscountCodeRepository;
import sk.ukf.pizzeria.repository.IngredientRepository;
import sk.ukf.pizzeria.repository.PizzaRepository;
import sk.ukf.pizzeria.repository.PizzaVariantRepository;
import sk.ukf.pizzeria.repository.OrderItemRepository;
import sk.ukf.pizzeria.repository.OrderStatusHistoryRepository;
import sk.ukf.pizzeria.repository.TagRepository;

@SpringBootTest
@Transactional
class RepositoryIntegrationTests {
    @Autowired private EntityManager entityManager;
    @Autowired private PizzaRepository pizzas;
    @Autowired private TagRepository tags;
    @Autowired private IngredientRepository ingredients;
    @Autowired private AppUserRepository users;
    @Autowired private CartRepository carts;
    @Autowired private DiscountCodeRepository discounts;
    @Autowired private PizzaVariantRepository variants;
    @Autowired private CartItemRepository cartItems;
    @Autowired private CustomerOrderRepository orders;
    @Autowired private OrderItemRepository orderItems;
    @Autowired private OrderStatusHistoryRepository histories;

    @Test
    void searchesActivePizzasAndUsesDatabaseTimestamps() {
        String key = UUID.randomUUID().toString();
        Tag tag = new Tag();
        tag.setName("Tag " + key);
        tags.saveAndFlush(tag);
        Tag secondTag = new Tag();
        secondTag.setName("Druhy " + key);
        tags.saveAndFlush(secondTag);

        Pizza matching = pizza("Test " + key + " ABC", "test-" + key);
        matching.getTags().add(tag);
        matching.getTags().add(secondTag);
        pizzas.saveAndFlush(matching);
        Pizza inactive = pizza("Test " + key + " inactive", "inactive-" + key);
        inactive.setActive(false);
        pizzas.saveAndFlush(inactive);
        Pizza deleted = pizza("Test " + key + " deleted", "deleted-" + key);
        deleted.setDeletedAt(LocalDateTime.now().withNano(0));
        pizzas.saveAndFlush(deleted);

        assertNotNull(matching.getCreatedAt());
        assertNotNull(matching.getUpdatedAt());
        assertEquals(1L, matchingTimestampCount(matching));
        assertEquals(List.of(matching.getId()), ids(pizzas.searchActive(key.toUpperCase(), null)));
        assertEquals(List.of(matching.getId()), ids(pizzas.searchActive(key, tag.getId())));
        assertTrue(ids(pizzas.searchActive(null, tag.getId())).contains(matching.getId()));
        assertTrue(ids(pizzas.searchActive(" \t\n ", tag.getId())).contains(matching.getId()));
        assertTrue(pizzas.searchActive(key, Long.MAX_VALUE).isEmpty());
        assertTrue(pizzas.searchActive(key + "%", null).isEmpty());
        assertTrue(pizzas.existsBySlug(matching.getSlug()));
        assertEquals(matching.getId(), pizzas.findBySlug(matching.getSlug()).orElseThrow().getId());

        matching.setDescription("Zmena");
        pizzas.saveAndFlush(matching);
        assertNotNull(matching.getUpdatedAt());
        assertEquals(1L, matchingTimestampCount(matching));
    }

    @Test
    void loadsOfferRelationsAndHidesInactiveOrDeletedDetails() {
        String key = UUID.randomUUID().toString();
        Tag first = new Tag();
        first.setName("A " + key);
        tags.saveAndFlush(first);
        Tag second = new Tag();
        second.setName("B " + key);
        tags.saveAndFlush(second);
        Ingredient ingredient = new Ingredient();
        ingredient.setName("Bazalka " + key);
        ingredient.setType(IngredientType.VEGAN);
        ingredients.saveAndFlush(ingredient);
        Pizza visible = pizza("Ponuka " + key, "ponuka-" + key);
        visible.getTags().add(first);
        visible.getTags().add(second);
        visible.getIngredients().add(ingredient);
        pizzas.saveAndFlush(visible);
        Pizza inactive = pizza("Skrytá " + key, "skryta-" + key);
        inactive.setActive(false);
        pizzas.saveAndFlush(inactive);
        Pizza deleted = pizza("Zmazaná " + key, "zmazana-" + key);
        deleted.setDeletedAt(LocalDateTime.now().withNano(0));
        pizzas.saveAndFlush(deleted);
        entityManager.clear();

        Pizza listing = pizzas.searchActive(key, first.getId()).getFirst();
        assertTrue(Hibernate.isInitialized(listing.getTags()));
        assertEquals(2, listing.getTags().size());
        entityManager.clear();
        Pizza detail = pizzas.findBySlugAndActiveTrueAndDeletedAtIsNull(visible.getSlug()).orElseThrow();
        assertTrue(Hibernate.isInitialized(detail.getIngredients()));
        assertEquals(1, detail.getIngredients().size());
        assertTrue(pizzas.findBySlugAndActiveTrueAndDeletedAtIsNull(inactive.getSlug()).isEmpty());
        assertTrue(pizzas.findBySlugAndActiveTrueAndDeletedAtIsNull(deleted.getSlug()).isEmpty());
    }

    @Test
    void supportsLookupsAndCustomerOwnership() {
        String key = UUID.randomUUID().toString();
        AppUser owner = user("owner-" + key + "@example.sk");
        AppUser other = user("other-" + key + "@example.sk");
        users.saveAndFlush(owner);
        users.saveAndFlush(other);
        Cart cart = new Cart();
        cart.setUser(owner);
        carts.saveAndFlush(cart);
        DiscountCode discount = new DiscountCode();
        discount.setCode("D" + key.substring(0, 20));
        discount.setPercent((byte) 10);
        discount.setUser(owner);
        discounts.saveAndFlush(discount);
        Ingredient ingredient = new Ingredient();
        ingredient.setName("Ingrediencia " + key);
        ingredient.setType(IngredientType.VEGAN);
        ingredients.saveAndFlush(ingredient);
        Tag tag = new Tag();
        tag.setName("Znacka " + key);
        tags.saveAndFlush(tag);

        assertTrue(users.existsByEmail(owner.getEmail()));
        assertEquals(owner.getId(), users.findByEmail(owner.getEmail()).orElseThrow().getId());
        assertTrue(carts.findByIdAndUserId(cart.getId(), owner.getId()).isPresent());
        assertTrue(carts.findByIdAndUserId(cart.getId(), other.getId()).isEmpty());
        assertTrue(discounts.findByCodeAndUserId(discount.getCode(), owner.getId()).isPresent());
        assertTrue(discounts.findByIdAndUserId(discount.getId(), other.getId()).isEmpty());
        assertEquals(ingredient.getId(), ingredients.findByName(ingredient.getName()).orElseThrow().getId());
        assertTrue(ingredients.findByDeletedAtIsNullOrderByName().stream().anyMatch(i -> i.getId().equals(ingredient.getId())));
        assertEquals(tag.getId(), tags.findByName(tag.getName()).orElseThrow().getId());
        assertTrue(tags.findByDeletedAtIsNullOrderByName().stream().anyMatch(t -> t.getId().equals(tag.getId())));
        assertFalse(discount.getUsed());
        assertNotNull(discount.getCreatedAt());
    }

    @Test
    void persistsVariantsCartAndOrderSnapshots() {
        String key = UUID.randomUUID().toString();
        AppUser owner = users.saveAndFlush(user("order-" + key + "@example.sk"));
        AppUser other = users.saveAndFlush(user("other-order-" + key + "@example.sk"));
        Pizza pizza = pizzas.saveAndFlush(pizza("Pizza " + key, "order-" + key));
        PizzaVariant variant = new PizzaVariant();
        variant.setPizza(pizza);
        variant.setSize(PizzaSize.MEDIUM);
        variant.setSizeLabel("Stredná");
        variant.setDiameterCm((short) 32);
        variant.setPrice(new BigDecimal("9.50"));
        variants.saveAndFlush(variant);
        Cart cart = new Cart();
        cart.setUser(owner);
        carts.saveAndFlush(cart);
        CartItem cartItem = new CartItem();
        cartItem.setCart(cart);
        cartItem.setPizzaVariant(variant);
        cartItem.setQuantity(2);
        cartItems.saveAndFlush(cartItem);
        CustomerOrder order = new CustomerOrder();
        order.setUser(owner);
        order.setCustomerName("Test");
        order.setCustomerEmail(owner.getEmail());
        order.setCustomerPhone("0911111111");
        order.setDeliveryStreet("Hlavná 1");
        order.setDeliveryCity("Nitra");
        order.setDeliveryPostalCode("94901");
        order.setSubtotal(new BigDecimal("19.00"));
        order.setTotalPrice(new BigDecimal("19.00"));
        orders.saveAndFlush(order);
        OrderItem item = new OrderItem();
        item.setOrder(order);
        item.setPizzaVariant(variant);
        item.setPizzaName(pizza.getName());
        item.setSizeLabel(variant.getSizeLabel());
        item.setUnitPrice(variant.getPrice());
        item.setQuantity(2);
        item.setLineTotal(new BigDecimal("19.00"));
        orderItems.saveAndFlush(item);
        OrderStatusHistory history = new OrderStatusHistory();
        history.setOrder(order);
        history.setNewStatus("NEW");
        history.setChangedBy(owner);
        histories.saveAndFlush(history);

        assertNotNull(history.getChangedAt());
        Long variantId = variant.getId();
        Long orderId = order.getId();
        Long historyId = history.getId();
        entityManager.clear();
        assertEquals(PizzaSize.MEDIUM, variants.findById(variantId).orElseThrow().getSize());
        assertEquals((short) 32, variants.findById(variantId).orElseThrow().getDiameterCm());
        assertEquals(new BigDecimal("9.50"), variants.findById(variantId).orElseThrow().getPrice());
        assertEquals(OrderStatus.NEW, orders.findByIdAndUserId(orderId, owner.getId()).orElseThrow().getStatus());
        assertTrue(orders.findByIdAndUserId(orderId, other.getId()).isEmpty());
        assertTrue(orders.findByStatus(OrderStatus.NEW).stream().anyMatch(o -> o.getId().equals(orderId)));
        assertEquals("NEW", histories.findById(historyId).orElseThrow().getNewStatus());
    }

    private long matchingTimestampCount(Pizza pizza) {
        return ((Number) entityManager.createNativeQuery(
                "select count(*) from pizza where id = :id and created_at = :created and updated_at = :updated")
            .setParameter("id", pizza.getId())
            .setParameter("created", pizza.getCreatedAt())
            .setParameter("updated", pizza.getUpdatedAt())
            .getSingleResult()).longValue();
    }

    private static Pizza pizza(String name, String slug) {
        Pizza pizza = new Pizza();
        pizza.setName(name);
        pizza.setSlug(slug);
        return pizza;
    }

    private static AppUser user(String email) {
        AppUser user = new AppUser();
        user.setEmail(email);
        user.setPasswordHash("test");
        user.setFirstName("Test");
        user.setLastName("Pouzivatel");
        user.setRole(UserRole.CUSTOMER);
        return user;
    }

    private static List<Long> ids(List<Pizza> pizzas) {
        return pizzas.stream().map(Pizza::getId).toList();
    }
}
