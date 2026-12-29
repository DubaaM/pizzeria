package sk.ukf.pizzeria.controller;

import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import sk.ukf.pizzeria.dto.CookIngredientForm;
import sk.ukf.pizzeria.entity.IngredientType;
import sk.ukf.pizzeria.service.CookIngredientService;
import sk.ukf.pizzeria.service.CookPizzaService;

@Controller
@RequestMapping("/cook/ingredients")
public class CookIngredientController {
    private final CookIngredientService ingredients;

    public CookIngredientController(CookIngredientService ingredients) {
        this.ingredients = ingredients;
    }

    @InitBinder("ingredientForm")
    void bindForm(WebDataBinder binder) {
        binder.setAllowedFields("name", "type");
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("ingredients", ingredients.list());
        return "cook/ingredients";
    }

    @GetMapping("/new")
    public String newForm(Model model) {
        model.addAttribute("ingredientForm", new CookIngredientForm());
        return form(model, null);
    }

    @PostMapping("/new")
    public String create(@Valid @ModelAttribute("ingredientForm") CookIngredientForm input, BindingResult errors,
                         Model model, RedirectAttributes redirect) {
        if (!errors.hasErrors()) {
            try {
                ingredients.create(input);
                redirect.addFlashAttribute("successMessage", "Ingrediencia bola uložená.");
                return "redirect:/cook/ingredients";
            } catch (CookPizzaService.FormError error) {
                errors.rejectValue(error.getField(), "invalid", error.getMessage());
            }
        }
        return form(model, null);
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model) {
        model.addAttribute("ingredientForm", ingredients.editForm(id));
        return form(model, id);
    }

    @PostMapping("/{id}/edit")
    public String edit(@PathVariable Long id, @Valid @ModelAttribute("ingredientForm") CookIngredientForm input,
                       BindingResult errors, Model model, RedirectAttributes redirect) {
        if (!errors.hasErrors()) {
            try {
                ingredients.update(id, input);
                redirect.addFlashAttribute("successMessage", "Ingrediencia bola upravená.");
                return "redirect:/cook/ingredients";
            } catch (CookPizzaService.FormError error) {
                errors.rejectValue(error.getField(), "invalid", error.getMessage());
            }
        } else {
            ingredients.requireExisting(id);
        }
        return form(model, id);
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        try {
            ingredients.delete(id);
            redirect.addFlashAttribute("successMessage", "Ingrediencia bola odstránená.");
        } catch (CookPizzaService.FormError error) {
            redirect.addFlashAttribute("errorMessage", error.getMessage());
        }
        return "redirect:/cook/ingredients";
    }

    private String form(Model model, Long id) {
        model.addAttribute("ingredientId", id);
        model.addAttribute("types", IngredientType.values());
        return "cook/ingredient-form";
    }
}
