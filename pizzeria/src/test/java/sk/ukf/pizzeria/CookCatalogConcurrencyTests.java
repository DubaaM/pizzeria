package sk.ukf.pizzeria;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.concurrent.DelegatingSecurityContextExecutorService;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.transaction.support.TransactionTemplate;
import sk.ukf.pizzeria.dto.CookIngredientForm;
import sk.ukf.pizzeria.dto.CookPizzaForm;
import sk.ukf.pizzeria.dto.CookTagForm;
import sk.ukf.pizzeria.entity.IngredientType;
import sk.ukf.pizzeria.repository.IngredientRepository;
import sk.ukf.pizzeria.repository.TagRepository;
import sk.ukf.pizzeria.service.CookIngredientService;
import sk.ukf.pizzeria.service.CookPizzaService;
import sk.ukf.pizzeria.service.CookTagService;

/** Not transactional on purpose: two real transactions meet in the database, so the data is removed by hand. */
@SpringBootTest
@WithMockUser(roles = "COOK")
class CookCatalogConcurrencyTests {
    @Autowired private CookIngredientService ingredientService;
    @Autowired private CookTagService tagService;
    @Autowired private CookPizzaService pizzaService;
    @Autowired private IngredientRepository ingredients;
    @Autowired private TagRepository tags;
    @Autowired private TransactionTemplate transaction;
    @Autowired private JdbcTemplate jdbc;
    private final String key = UUID.randomUUID().toString();

    @AfterEach
    void cleanup() {
        for (String table : List.of("pizza", "ingredient", "tag")) {
            jdbc.update("delete from " + table + " where name like ?", "%" + key);
        }
    }

    @Test
    void sameNewNameIsSavedOnce() throws Exception {
        assertEquals("Ingredienciu s rovnakým názvom práve uložil niekto iný. Skúste to znova.", loserError("name",
            () -> ingredientService.create(ingredientForm("X " + key, IngredientType.VEGAN)),
            () -> ingredientService.create(ingredientForm("X " + key, IngredientType.MEAT))));
        assertEquals("Označenie s rovnakým názvom práve uložil niekto iný. Skúste to znova.", loserError("name",
            () -> tagService.create(tagForm("X " + key)), () -> tagService.create(tagForm("X " + key))));
    }

    @Test
    void renamingToTheSameNameSucceedsOnce() throws Exception {
        Long first = ingredient("A " + key, IngredientType.VEGAN);
        Long second = ingredient("B " + key, IngredientType.VEGAN);
        loserError("name", () -> ingredientService.update(first, ingredientForm("X " + key, IngredientType.VEGAN)),
            () -> ingredientService.update(second, ingredientForm("X " + key, IngredientType.VEGAN)));
        Long firstTag = tag("A " + key);
        Long secondTag = tag("B " + key);
        loserError("name", () -> tagService.update(firstTag, tagForm("X " + key)),
            () -> tagService.update(secondTag, tagForm("X " + key)));
    }

    @Test
    void deletedRowIsRestoredOnlyOnce() throws Exception {
        Long id = ingredient("X " + key, IngredientType.VEGAN);
        ingredientService.delete(id);
        loserError("name", () -> ingredientService.create(ingredientForm("X " + key, IngredientType.VEGAN)),
            () -> ingredientService.create(ingredientForm("X " + key, IngredientType.MEAT)));
        assertEquals(IngredientType.VEGAN, ingredients.findById(id).orElseThrow().getType());
    }

    @Test
    void pizzaSavedFirstBlocksDeleteAndTypeChange() throws Exception {
        Long base = ingredient("Base " + key, IngredientType.BASE_TOMATO);
        Long topping = ingredient("Topping " + key, IngredientType.VEGAN);
        Long tag = tag("Tag " + key);
        loserError("name", () -> createPizza("P1 " + key, List.of(base), List.of()), () -> ingredientService.delete(base));
        loserError("name", () -> createPizza("P2 " + key, List.of(base), List.of(tag)), () -> tagService.delete(tag));
        loserError("type", () -> createPizza("P3 " + key, List.of(base, topping), List.of()),
            () -> ingredientService.update(topping, ingredientForm("Topping " + key, IngredientType.BASE_CREAM)));
    }

    @Test
    void deleteOrTypeChangeSavedFirstBlocksPizza() throws Exception {
        Long base = ingredient("Base " + key, IngredientType.BASE_TOMATO);
        Long topping = ingredient("Topping " + key, IngredientType.VEGAN);
        Long tag = tag("Tag " + key);
        loserError("tagIds", () -> tagService.delete(tag), () -> createPizza("P1 " + key, List.of(base), List.of(tag)));
        loserError("ingredientIds",
            () -> ingredientService.update(topping, ingredientForm("Topping " + key, IngredientType.BASE_CREAM)),
            () -> createPizza("P2 " + key, List.of(base, topping), List.of()));
        loserError("ingredientIds", () -> ingredientService.delete(base),
            () -> createPizza("P3 " + key, List.of(base), List.of()));
    }

    /** Runs the second action while the first is uncommitted, checks that it waits, and returns its form error. */
    private String loserError(String field, Runnable first, Runnable second) throws Exception {
        try (ExecutorService executor = new DelegatingSecurityContextExecutorService(Executors.newSingleThreadExecutor())) {
            Future<?> loser = transaction.execute(status -> {
                first.run();
                Future<?> waiting = executor.submit(second);
                assertThrows(TimeoutException.class, () -> waiting.get(700, TimeUnit.MILLISECONDS));
                return waiting;
            });
            ExecutionException failure = assertThrows(ExecutionException.class, () -> loser.get(20, TimeUnit.SECONDS));
            CookPizzaService.FormError error = assertInstanceOf(CookPizzaService.FormError.class, failure.getCause());
            assertEquals(field, error.getField());
            return error.getMessage();
        }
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
}
