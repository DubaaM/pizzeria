package sk.ukf.pizzeria;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.dao.DataIntegrityViolationException;
import sk.ukf.pizzeria.dto.CookPizzaForm;
import sk.ukf.pizzeria.entity.Ingredient;
import sk.ukf.pizzeria.entity.IngredientType;
import sk.ukf.pizzeria.repository.IngredientRepository;
import sk.ukf.pizzeria.repository.PizzaRepository;
import sk.ukf.pizzeria.repository.PizzaVariantRepository;
import sk.ukf.pizzeria.repository.TagRepository;
import sk.ukf.pizzeria.service.CookPizzaService;

class CookPizzaServiceTests {
    private final PizzaRepository pizzas = Mockito.mock(PizzaRepository.class);
    private final IngredientRepository ingredients = Mockito.mock(IngredientRepository.class);
    private final CookPizzaService service = new CookPizzaService(pizzas,
        Mockito.mock(PizzaVariantRepository.class), ingredients, Mockito.mock(TagRepository.class));

    @Test
    void concurrentInsertBecomesFormErrorOnName() {
        Ingredient base = new Ingredient();
        base.setType(IngredientType.BASE_TOMATO);
        when(ingredients.findAllForUpdate(any())).thenReturn(List.of(base));
        when(pizzas.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("duplicate slug"));
        CookPizzaForm form = new CookPizzaForm();
        form.setName("Margherita");
        form.setSmallPrice(BigDecimal.ONE);
        form.setMediumPrice(BigDecimal.ONE);
        form.setLargePrice(BigDecimal.ONE);
        form.setIngredientIds(List.of(1L));
        CookPizzaService.FormError error = assertThrows(CookPizzaService.FormError.class, () -> service.create(form));
        assertEquals("name", error.getField());
        assertEquals("Pizzu s rovnakým alebo podobným názvom práve uložil niekto iný. Skúste to znova.",
            error.getMessage());
    }
}
