package sk.ukf.pizzeria;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import sk.ukf.pizzeria.dto.CookIngredientForm;
import sk.ukf.pizzeria.dto.CookPizzaForm;
import sk.ukf.pizzeria.dto.CookTagForm;
import sk.ukf.pizzeria.entity.IngredientType;
import sk.ukf.pizzeria.entity.Pizza;
import sk.ukf.pizzeria.repository.IngredientRepository;
import sk.ukf.pizzeria.repository.PizzaRepository;
import sk.ukf.pizzeria.repository.TagRepository;
import sk.ukf.pizzeria.service.CookIngredientService;
import sk.ukf.pizzeria.service.CookPizzaService;
import sk.ukf.pizzeria.service.CookTagService;
import sk.ukf.pizzeria.service.PizzaOfferService;

@SpringBootTest
@Transactional
@WithMockUser(roles = "COOK")
class CookCatalogIntegrationTests {
    @Autowired private CookIngredientService ingredientService;
    @Autowired private CookTagService tagService;
    @Autowired private CookPizzaService pizzaService;
    @Autowired private PizzaOfferService offers;
    @Autowired private IngredientRepository ingredients;
    @Autowired private TagRepository tags;
    @Autowired private PizzaRepository pizzas;
    @Autowired private EntityManager entityManager;
    private String key;
    private Long tomato;

    @BeforeEach
    void setup() {
        key = UUID.randomUUID().toString();
        tomato = ingredient("Tomato " + key, IngredientType.BASE_TOMATO);
    }

    @Test
    void createsEditsAndListsIngredientsAndTags() {
        Long tag = tag("Tag " + key);
        ingredientService.update(tomato, ingredientForm("  Cream " + key + " ", IngredientType.BASE_CREAM));
        tagService.update(tag, tagForm("Nový " + key));
        reload();
        assertEquals("Cream " + key, ingredientService.editForm(tomato).getName());
        assertTrue(ingredientService.list().stream()
            .anyMatch(i -> i.id().equals(tomato) && i.type() == IngredientType.BASE_CREAM));
        assertTrue(tagService.list().stream().anyMatch(t -> t.id().equals(tag) && t.name().equals("Nový " + key)));
    }

    @Test
    void otherRolesCannotInvokeServices() {
        SecurityContextHolder.getContext().setAuthentication(
            new TestingAuthenticationToken("customer", "", "ROLE_CUSTOMER"));
        assertThrows(AccessDeniedException.class, () -> ingredientService.list());
        assertThrows(AccessDeniedException.class, () -> ingredientService.delete(tomato));
        assertThrows(AccessDeniedException.class, () -> tagService.list());
        assertThrows(AccessDeniedException.class, () -> tagService.create(tagForm("Tag " + key)));
    }

    @Test
    void refusesToDeleteWhatAPizzaUsesEvenWhenItIsRetired() {
        Long tag = tag("Tag " + key);
        createPizza("Pizza " + key, List.of(tomato), List.of(tag));
        Long pizzaId = pizza("Pizza " + key).getId();
        pizzaService.retire(pizzaId);
        reload();
        assertEquals("Ingredienciu nemožno odstrániť, používajú ju pizze: Pizza " + key + ". Najprv ju z nich odoberte.",
            formError("name", () -> ingredientService.delete(tomato)).getMessage());
        assertEquals("Označenie nemožno odstrániť, používajú ho pizze: Pizza " + key + ". Najprv ho z nich odoberte.",
            formError("name", () -> tagService.delete(tag)).getMessage());
        assertEquals(List.of(tomato), pizzaService.editForm(pizzaId).getIngredientIds());
        assertEquals(List.of(tag), pizzaService.editForm(pizzaId).getTagIds());
    }

    @Test
    void deletesUnusedAndRestoresItUnderTheSameName() {
        Long tag = tag("Tag " + key);
        ingredientService.delete(tomato);
        tagService.delete(tag);
        reload();
        assertNotNull(ingredients.findById(tomato).orElseThrow().getDeletedAt());
        assertFalse(ingredientService.list().stream().anyMatch(i -> i.id().equals(tomato)));
        assertFalse(tagService.list().stream().anyMatch(t -> t.id().equals(tag)));
        assertThrows(ResponseStatusException.class, () -> ingredientService.delete(tomato));
        assertThrows(ResponseStatusException.class, () -> tagService.editForm(tag));
        assertEquals(tomato, ingredient("Tomato " + key, IngredientType.MEAT));
        assertEquals(tag, tag("Tag " + key));
        reload();
        assertNull(ingredients.findById(tomato).orElseThrow().getDeletedAt());
        assertEquals(IngredientType.MEAT, ingredients.findById(tomato).orElseThrow().getType());
        assertNull(tags.findById(tag).orElseThrow().getDeletedAt());
    }

    @Test
    void rejectsNamesOfExistingAndDeletedRows() {
        Long other = ingredient("Other " + key, IngredientType.VEGAN);
        Long tag = tag("Tag " + key);
        Long otherTag = tag("Other " + key);
        formError("name", () -> ingredientService.create(ingredientForm("TOMATO " + key, IngredientType.VEGAN)));
        formError("name", () -> tagService.create(tagForm("TAG " + key)));
        assertEquals("Ingrediencia s týmto názvom už existuje.", formError("name",
            () -> ingredientService.update(other, ingredientForm("Tomato " + key, IngredientType.VEGAN))).getMessage());
        assertEquals("Označenie s týmto názvom už existuje.",
            formError("name", () -> tagService.update(otherTag, tagForm("Tag " + key))).getMessage());
        ingredientService.delete(tomato);
        tagService.delete(tag);
        reload();
        assertEquals("Tento názov patrí odstránenej ingrediencii. Zvoľte iný názov.", formError("name",
            () -> ingredientService.update(other, ingredientForm("Tomato " + key, IngredientType.VEGAN))).getMessage());
        assertEquals("Tento názov patrí odstránenému označeniu. Zvoľte iný názov.",
            formError("name", () -> tagService.update(otherTag, tagForm("Tag " + key))).getMessage());
    }

    @Test
    void restoresDeletedPizzaWhoseIngredientAndTagWereDeletedMeanwhile() {
        Long ham = ingredient("Ham " + key, IngredientType.MEAT);
        Long tag = tag("Tag " + key);
        createPizza("Pizza " + key, List.of(tomato, ham), List.of(tag));
        Long pizzaId = pizza("Pizza " + key).getId();
        pizzaService.delete(pizzaId);
        reload();
        // Only a deleted pizza uses them, so all of them can be deleted, the base included.
        ingredientService.delete(ham);
        ingredientService.delete(tomato);
        tagService.delete(tag);
        Long cream = ingredient("Cream " + key, IngredientType.BASE_CREAM);
        reload();
        createPizza("Pizza " + key, List.of(cream), List.of());
        reload();
        Pizza restored = pizza("Pizza " + key);
        assertEquals(pizzaId, restored.getId());
        assertNull(restored.getDeletedAt());
        assertTrue(restored.getActive());
        assertEquals(List.of(cream), restored.getIngredients().stream().map(i -> i.getId()).toList());
        assertTrue(restored.getTags().isEmpty());
        assertEquals("VEGETARIAN", offers.detail(restored.getSlug()).badge());
    }

    @Test
    void typeChangeKeepsExactlyOneBase() {
        Long basil = ingredient("Basil " + key, IngredientType.VEGAN);
        createPizza("Pizza " + key, List.of(tomato, basil), List.of());
        reload();
        String message = "Typ nemožno zmeniť, tieto pizze by nemali práve jeden základ: Pizza " + key + ".";
        assertEquals(message, formError("type",
            () -> ingredientService.update(tomato, ingredientForm("Tomato " + key, IngredientType.VEGAN))).getMessage());
        assertEquals(message, formError("type",
            () -> ingredientService.update(basil, ingredientForm("Basil " + key, IngredientType.BASE_CREAM))).getMessage());
        reload();
        assertEquals(IngredientType.BASE_TOMATO, ingredients.findById(tomato).orElseThrow().getType());
        ingredientService.update(tomato, ingredientForm("Tomato " + key, IngredientType.BASE_CREAM));
        Long unused = ingredient("Unused " + key, IngredientType.VEGAN);
        ingredientService.update(unused, ingredientForm("Unused " + key, IngredientType.BASE_TOMATO));
    }

    @Test
    void badgeFollowsIngredientTypes() {
        Long topping = ingredient("Topping " + key, IngredientType.VEGAN);
        createPizza("Pizza " + key, List.of(tomato, topping), List.of());
        assertEquals("VEGAN", badge());
        ingredientService.update(topping, ingredientForm("Topping " + key, IngredientType.VEGETARIAN));
        assertEquals("VEGETARIAN", badge());
        ingredientService.update(topping, ingredientForm("Topping " + key, IngredientType.MEAT));
        assertNull(badge());
    }

    private String badge() {
        reload();
        return offers.detail(pizza("Pizza " + key).getSlug()).badge();
    }

    private Pizza pizza(String name) {
        return pizzas.findByNameIgnoreCase(name).getFirst();
    }

    private void reload() {
        entityManager.flush();
        entityManager.clear();
    }

    private void createPizza(String pizzaName, List<Long> ingredientIds, List<Long> tagIds) {
        pizzaService.create(pizzaForm(pizzaName, ingredientIds, tagIds));
    }

    private static CookPizzaForm pizzaForm(String pizzaName, List<Long> ingredientIds, List<Long> tagIds) {
        CookPizzaForm form = new CookPizzaForm();
        form.setName(pizzaName);
        form.setSmallPrice(new BigDecimal("7.00"));
        form.setMediumPrice(new BigDecimal("9.00"));
        form.setLargePrice(new BigDecimal("11.00"));
        form.setIngredientIds(ingredientIds);
        form.setTagIds(tagIds);
        return form;
    }

    private Long ingredient(String name, IngredientType type) {
        ingredientService.create(ingredientForm(name, type));
        return ingredients.findIdByName(name).orElseThrow();
    }

    private static CookIngredientForm ingredientForm(String name, IngredientType type) {
        CookIngredientForm form = new CookIngredientForm();
        form.setName(name);
        form.setType(type);
        return form;
    }

    private Long tag(String name) {
        tagService.create(tagForm(name));
        return tags.findIdByName(name).orElseThrow();
    }

    private static CookTagForm tagForm(String name) {
        CookTagForm form = new CookTagForm();
        form.setName(name);
        return form;
    }

    private static CookPizzaService.FormError formError(String field, Executable action) {
        CookPizzaService.FormError error = assertThrows(CookPizzaService.FormError.class, action);
        assertEquals(field, error.getField());
        return error;
    }
}
