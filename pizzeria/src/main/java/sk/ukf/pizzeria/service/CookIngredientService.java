package sk.ukf.pizzeria.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import sk.ukf.pizzeria.dto.CookIngredientForm;
import sk.ukf.pizzeria.dto.CookIngredientView;
import sk.ukf.pizzeria.entity.Ingredient;
import sk.ukf.pizzeria.entity.IngredientType;
import sk.ukf.pizzeria.entity.Pizza;
import sk.ukf.pizzeria.repository.IngredientRepository;
import sk.ukf.pizzeria.repository.PizzaRepository;

@Service
@PreAuthorize("hasRole('COOK')")
public class CookIngredientService {
    private final IngredientRepository ingredients;
    private final PizzaRepository pizzas;

    public CookIngredientService(IngredientRepository ingredients, PizzaRepository pizzas) {
        this.ingredients = ingredients;
        this.pizzas = pizzas;
    }

    @Transactional(readOnly = true)
    public List<CookIngredientView> list() {
        return ingredients.findByDeletedAtIsNullOrderByName().stream()
            .map(ingredient -> new CookIngredientView(ingredient.getId(), ingredient.getName(), ingredient.getType())).toList();
    }

    @Transactional(readOnly = true)
    public CookIngredientForm editForm(Long id) {
        Ingredient ingredient = find(id);
        CookIngredientForm form = new CookIngredientForm();
        form.setName(ingredient.getName());
        form.setType(ingredient.getType());
        return form;
    }

    @Transactional(readOnly = true)
    public void requireExisting(Long id) {
        find(id);
    }

    @Transactional
    public void create(CookIngredientForm form) {
        // The name is unique among deleted rows too, so a deleted ingredient is restored instead of inserted again.
        // The lock lets only one of two concurrent requests restore it; the other one gets the duplicate error.
        Ingredient ingredient = ingredients.findIdByName(form.getName())
            .map(id -> ingredients.findAllForUpdate(List.of(id)).getFirst()).orElseGet(Ingredient::new);
        if (ingredient.getId() != null && ingredient.getDeletedAt() == null) {
            throw new CookPizzaService.FormError("name", "Ingrediencia s týmto názvom už existuje.");
        }
        save(ingredient, form);
    }

    @Transactional
    public void update(Long id, CookIngredientForm form) {
        Ingredient ingredient = lock(id);
        ingredients.findIdByName(form.getName()).filter(other -> !other.equals(id)).flatMap(ingredients::findById)
            .ifPresent(other -> {
                throw new CookPizzaService.FormError("name", other.getDeletedAt() == null
                    ? "Ingrediencia s týmto názvom už existuje."
                    : "Tento názov patrí odstránenej ingrediencii. Zvoľte iný názov.");
            });
        save(ingredient, form);
    }

    @Transactional
    public void delete(Long id) {
        Ingredient ingredient = lock(id);
        List<Pizza> users = pizzas.findByIngredients_IdAndDeletedAtIsNullOrderByNameAscIdAsc(id);
        if (!users.isEmpty()) {
            throw new CookPizzaService.FormError("name", "Ingredienciu nemožno odstrániť, používajú ju pizze: "
                + names(users) + ". Najprv ju z nich odoberte.");
        }
        ingredient.setDeletedAt(LocalDateTime.now());
    }

    private void save(Ingredient current, CookIngredientForm form) {
        if (current.getId() != null && isBase(current.getType()) != isBase(form.getType())) {
            requireOneBaseAfterChange(current.getId(), isBase(form.getType()));
        }
        current.setName(form.getName());
        current.setType(form.getType());
        current.setDeletedAt(null);
        try {
            ingredients.saveAndFlush(current);
        } catch (DataIntegrityViolationException ex) {
            // The form is already validated, so only a concurrent save of the same unique name can end here.
            throw new CookPizzaService.FormError("name",
                "Ingredienciu s rovnakým názvom práve uložil niekto iný. Skúste to znova.");
        }
    }

    private void requireOneBaseAfterChange(Long id, boolean becomesBase) {
        List<Pizza> broken = pizzas.findByIngredients_IdAndDeletedAtIsNullOrderByNameAscIdAsc(id).stream()
            .filter(pizza -> pizza.getIngredients().stream()
                .filter(i -> i.getId().equals(id) ? becomesBase : isBase(i.getType())).count() != 1)
            .toList();
        if (!broken.isEmpty()) {
            throw new CookPizzaService.FormError("type",
                "Typ nemožno zmeniť, tieto pizze by nemali práve jeden základ: " + names(broken) + ".");
        }
    }

    private static boolean isBase(IngredientType type) {
        return type == IngredientType.BASE_TOMATO || type == IngredientType.BASE_CREAM;
    }

    private Ingredient find(Long id) {
        return ingredients.findById(id).filter(ingredient -> ingredient.getDeletedAt() == null)
            .orElseThrow(CookIngredientService::notFound);
    }

    /** Must be the first query of the transaction, so that later reads see what the previous lock owner committed. */
    private Ingredient lock(Long id) {
        return ingredients.findAllForUpdate(List.of(id)).stream().filter(ingredient -> ingredient.getDeletedAt() == null)
            .findFirst().orElseThrow(CookIngredientService::notFound);
    }

    private static String names(List<Pizza> pizzas) {
        return pizzas.stream().map(Pizza::getName).collect(Collectors.joining(", "));
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
