package sk.ukf.pizzeria;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import sk.ukf.pizzeria.dto.CookPizzaForm;
import sk.ukf.pizzeria.entity.AppUser;
import sk.ukf.pizzeria.entity.CustomerOrder;
import sk.ukf.pizzeria.entity.Ingredient;
import sk.ukf.pizzeria.entity.IngredientType;
import sk.ukf.pizzeria.entity.OrderItem;
import sk.ukf.pizzeria.entity.Pizza;
import sk.ukf.pizzeria.entity.PizzaSize;
import sk.ukf.pizzeria.entity.PizzaVariant;
import sk.ukf.pizzeria.entity.UserRole;
import sk.ukf.pizzeria.repository.AppUserRepository;
import sk.ukf.pizzeria.repository.CustomerOrderRepository;
import sk.ukf.pizzeria.repository.IngredientRepository;
import sk.ukf.pizzeria.repository.OrderItemRepository;
import sk.ukf.pizzeria.repository.PizzaRepository;
import sk.ukf.pizzeria.repository.PizzaVariantRepository;
import sk.ukf.pizzeria.service.CookPizzaService;
import sk.ukf.pizzeria.service.PizzaOfferService;

@SpringBootTest
@Transactional
@WithMockUser(roles = "COOK")
class CookPizzaIntegrationTests {
    @Autowired private CookPizzaService service;
    @Autowired private PizzaOfferService offers;
    @Autowired private PizzaRepository pizzas;
    @Autowired private PizzaVariantRepository variants;
    @Autowired private IngredientRepository ingredients;
    @Autowired private AppUserRepository users;
    @Autowired private CustomerOrderRepository orders;
    @Autowired private OrderItemRepository orderItems;
    @Autowired private EntityManager entityManager;
    @Autowired private WebApplicationContext context;
    private Ingredient tomato;
    private Ingredient cream;
    private String name;

    @BeforeEach
    void setup() {
        String key = UUID.randomUUID().toString();
        name = "Skúšobná " + key;
        tomato = ingredient("Tomato " + key, IngredientType.BASE_TOMATO);
        cream = ingredient("Cream " + key, IngredientType.BASE_CREAM);
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotInvokeService() {
        assertThrows(AccessDeniedException.class, () -> service.list());
        assertThrows(AccessDeniedException.class, () -> service.create(form()));
    }

    @Test
    void rejectsNoBase() {
        CookPizzaForm form = form();
        form.setIngredientIds(List.of());
        CookPizzaService.FormError error = assertThrows(CookPizzaService.FormError.class, () -> service.create(form));
        assertEquals("ingredientIds", error.getField());
    }

    @Test
    void rejectsTwoBases() {
        CookPizzaForm form = form();
        form.setIngredientIds(List.of(tomato.getId(), cream.getId()));
        CookPizzaService.FormError error = assertThrows(CookPizzaService.FormError.class, () -> service.create(form));
        assertEquals("ingredientIds", error.getField());
    }

    @Test
    void retiresRestoresAndResurrectsSamePizzaWithoutChangingSlugOrVariantIds() {
        CookPizzaForm form = form();
        service.create(form);
        Pizza created = pizzas.findByNameIgnoreCase(name).getFirst();
        Long id = created.getId();
        String slug = created.getSlug();
        assertTrue(slug.startsWith("skusobna-"));
        List<Long> oldIds = variants.findByPizzaIdIn(List.of(id)).stream().map(PizzaVariant::getId).sorted().toList();
        assertEquals(3, oldIds.size());
        assertEquals(new BigDecimal("7.51"), variants.findByPizzaIdIn(List.of(id)).stream()
            .filter(v -> v.getSize() == PizzaSize.SMALL).findFirst().orElseThrow().getPrice());
        service.retire(id);
        entityManager.flush();
        assertFalse(offers.list(name, null).pizzas().stream().anyMatch(p -> p.slug().equals(slug)));
        assertTrue(service.list().stream().anyMatch(p -> p.id().equals(id) && !p.active()));
        service.restore(id);
        entityManager.flush();
        assertTrue(offers.list(name, null).pizzas().stream().anyMatch(p -> p.slug().equals(slug)));
        form.setName(name + " nová");
        service.update(id, form);
        assertEquals(slug, pizzas.findById(id).orElseThrow().getSlug());
        service.delete(id);
        entityManager.flush();
        assertNotNull(pizzas.findById(id).orElseThrow().getDeletedAt());
        service.create(form);
        entityManager.flush();
        Pizza restored = pizzas.findById(id).orElseThrow();
        assertTrue(restored.getActive());
        assertNull(restored.getDeletedAt());
        assertEquals(slug, restored.getSlug());
        assertEquals(oldIds, variants.findByPizzaIdIn(List.of(id)).stream().map(PizzaVariant::getId).sorted().toList());
    }

    @Test
    void changingRenamingAndDeletingPizzaDoesNotChangeHistoricalOrder() {
        CookPizzaForm form = form();
        service.create(form);
        Pizza pizza = pizzas.findByNameIgnoreCase(name).getFirst();
        PizzaVariant variant = variants.findByPizzaIdIn(List.of(pizza.getId())).stream()
            .filter(v -> v.getSize() == PizzaSize.SMALL).findFirst().orElseThrow();
        AppUser user = new AppUser();
        user.setEmail(UUID.randomUUID() + "@example.sk");
        user.setPasswordHash("test");
        user.setFirstName("Test");
        user.setLastName("Test");
        user.setRole(UserRole.CUSTOMER);
        users.saveAndFlush(user);
        CustomerOrder order = new CustomerOrder();
        order.setUser(user);
        order.setCustomerName("Test");
        order.setCustomerEmail(user.getEmail());
        order.setCustomerPhone("0911111111");
        order.setDeliveryStreet("Ulica 1");
        order.setDeliveryCity("Nitra");
        order.setDeliveryPostalCode("94901");
        order.setSubtotal(new BigDecimal("7.51"));
        order.setTotalPrice(new BigDecimal("7.51"));
        orders.saveAndFlush(order);
        OrderItem item = new OrderItem();
        item.setOrder(order);
        item.setPizzaVariant(variant);
        item.setPizzaName(name);
        item.setSizeLabel(variant.getSizeLabel());
        item.setUnitPrice(variant.getPrice());
        item.setQuantity(1);
        item.setLineTotal(variant.getPrice());
        orderItems.saveAndFlush(item);
        Long itemId = item.getId();
        form.setSmallPrice(new BigDecimal("19.99"));
        form.setName(name + " premenovaná");
        service.update(pizza.getId(), form);
        service.delete(pizza.getId());
        entityManager.flush();
        entityManager.clear();
        assertEquals(new BigDecimal("19.99"), variants.findById(variant.getId()).orElseThrow().getPrice());
        OrderItem oldItem = orderItems.findById(itemId).orElseThrow();
        assertEquals(new BigDecimal("7.51"), oldItem.getUnitPrice());
        assertEquals(new BigDecimal("7.51"), oldItem.getLineTotal());
        assertEquals("Malá", oldItem.getSizeLabel());
        assertEquals(new BigDecimal("7.51"), orders.findById(order.getId()).orElseThrow().getTotalPrice());
        assertEquals(name, oldItem.getPizzaName());
        assertEquals(variant.getId(), oldItem.getPizzaVariant().getId());
        Pizza changed = pizzas.findById(pizza.getId()).orElseThrow();
        assertEquals(name + " premenovaná", changed.getName());
        assertNotNull(changed.getDeletedAt());
    }

    @Test
    void nameWithoutAccentsResurrectsTheSameDeletedPizza() {
        CookPizzaForm form = form();
        form.setName("Krémová " + name);
        service.create(form);
        Pizza original = pizzas.findByNameIgnoreCase(form.getName()).getFirst();
        Long id = original.getId();
        String slug = original.getSlug();
        service.delete(id);
        entityManager.flush();
        form.setName("Kremova " + name);
        service.create(form);
        entityManager.flush();
        entityManager.clear();
        List<Pizza> matches = pizzas.findByNameIgnoreCase(form.getName());
        assertEquals(1, matches.size());
        assertEquals(id, matches.getFirst().getId());
        assertEquals(slug, matches.getFirst().getSlug());
        assertEquals(form.getName(), matches.getFirst().getName());
        assertNull(matches.getFirst().getDeletedAt());
    }

    @Test
    void renamingToTheNameOfDeletedPizzaExplainsTheConflict() {
        service.create(form());
        service.delete(pizzas.findByNameIgnoreCase(name).getFirst().getId());
        CookPizzaForm other = form();
        other.setName(name + " druhá");
        service.create(other);
        Long otherId = pizzas.findByNameIgnoreCase(other.getName()).getFirst().getId();
        other.setName(name);
        CookPizzaService.FormError error = assertThrows(CookPizzaService.FormError.class,
            () -> service.update(otherId, other));
        assertEquals("name", error.getField());
        assertEquals("Tento názov patrí odstránenej pizzi. Zvoľte iný názov.", error.getMessage());
    }

    @Test
    void rejectsImagesWithOtherSchemesThanHttp() {
        for (String path : List.of("javascript:alert(1)", "JavaScript:alert(1)", "data:image/png;base64,AAAA",
                "file:///C:/pizza.png")) {
            CookPizzaForm form = form();
            form.setImagePath(path);
            CookPizzaService.FormError error = assertThrows(CookPizzaService.FormError.class,
                () -> service.create(form), path);
            assertEquals("imagePath", error.getField());
        }
        CookPizzaForm form = form();
        form.setImagePath("https://example.com/pizza.png");
        service.create(form);
        assertEquals("https://example.com/pizza.png", pizzas.findByNameIgnoreCase(name).getFirst().getImagePath());
    }

    @Test
    void createsUniqueSlugForDifferentNamesWithTheSameNormalizedForm() {
        CookPizzaForm first = form();
        first.setName(name + "!");
        service.create(first);
        CookPizzaForm second = form();
        second.setName(name + "?");
        service.create(second);
        String firstSlug = pizzas.findByNameIgnoreCase(first.getName()).getFirst().getSlug();
        String secondSlug = pizzas.findByNameIgnoreCase(second.getName()).getFirst().getSlug();
        assertEquals(firstSlug + "-2", secondSlug);
    }

    @Test
    void rejectsImageWhoseEncodedFormExceedsDatabaseLimit() {
        CookPizzaForm form = form();
        form.setImagePath("images/" + "a ".repeat(110) + "a");
        CookPizzaService.FormError error = assertThrows(CookPizzaService.FormError.class, () -> service.create(form));
        assertEquals("imagePath", error.getField());
    }

    @Test
    void realControllerCreatesAndEditsPizza() throws Exception {
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        mvc.perform(post("/cook/pizzas/new").with(user("cook").roles("COOK")).with(csrf())
                .param("name", name).param("smallPrice", "7.505").param("mediumPrice", "9")
                .param("largePrice", "11").param("ingredientIds", tomato.getId().toString()))
            .andExpect(status().is3xxRedirection());
        Long id = pizzas.findByNameIgnoreCase(name).getFirst().getId();
        mvc.perform(get("/cook/pizzas/" + id + "/edit").with(user("cook").roles("COOK")))
            .andExpect(status().isOk()).andExpect(content().string(containsString(name.substring(name.indexOf(' ') + 1))))
            .andExpect(content().string(containsString("checked=\"checked\"")));
        mvc.perform(post("/cook/pizzas/" + id + "/edit").with(user("cook").roles("COOK")).with(csrf())
                .param("name", name).param("smallPrice", "8").param("mediumPrice", "9")
                .param("largePrice", "11").param("ingredientIds", tomato.getId().toString(), cream.getId().toString()))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Vyberte práve jeden základ pizze.")));
    }

    private CookPizzaForm form() {
        CookPizzaForm form = new CookPizzaForm();
        form.setName(name);
        form.setSmallPrice(new BigDecimal("7.505"));
        form.setMediumPrice(new BigDecimal("9.00"));
        form.setLargePrice(new BigDecimal("11.00"));
        form.setIngredientIds(List.of(tomato.getId()));
        return form;
    }

    private Ingredient ingredient(String value, IngredientType type) {
        Ingredient ingredient = new Ingredient();
        ingredient.setName(value);
        ingredient.setType(type);
        return ingredients.saveAndFlush(ingredient);
    }
}
