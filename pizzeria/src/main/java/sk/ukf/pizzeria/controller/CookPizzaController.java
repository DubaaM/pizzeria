package sk.ukf.pizzeria.controller;

import jakarta.validation.Valid;
import java.beans.PropertyEditorSupport;
import java.math.BigDecimal;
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
import sk.ukf.pizzeria.dto.CookPizzaForm;
import sk.ukf.pizzeria.service.CookPizzaService;

@Controller
@RequestMapping("/cook/pizzas")
public class CookPizzaController {
    private final CookPizzaService pizzas;

    public CookPizzaController(CookPizzaService pizzas) {
        this.pizzas = pizzas;
    }

    @InitBinder("pizzaForm")
    void bindForm(WebDataBinder binder) {
        binder.setAllowedFields("name", "description", "imagePath", "smallPrice", "mediumPrice", "largePrice",
            "ingredientIds", "tagIds");
        binder.registerCustomEditor(BigDecimal.class, new PriceEditor());
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("pizzas", pizzas.list());
        return "cook/pizzas";
    }

    @GetMapping("/new")
    public String newForm(Model model) {
        model.addAttribute("pizzaForm", new CookPizzaForm());
        return form(model, null);
    }

    @PostMapping("/new")
    public String create(@Valid @ModelAttribute("pizzaForm") CookPizzaForm input, BindingResult errors,
                         Model model, RedirectAttributes redirect) {
        if (!errors.hasErrors()) {
            try {
                pizzas.create(input);
                redirect.addFlashAttribute("successMessage", "Pizza bola uložená.");
                return "redirect:/cook/pizzas";
            } catch (CookPizzaService.FormError error) {
                errors.rejectValue(error.getField(), "invalid", error.getMessage());
            }
        }
        return form(model, null);
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model) {
        model.addAttribute("pizzaForm", pizzas.editForm(id));
        return form(model, id);
    }

    @PostMapping("/{id}/edit")
    public String edit(@PathVariable Long id, @Valid @ModelAttribute("pizzaForm") CookPizzaForm input,
                       BindingResult errors, Model model, RedirectAttributes redirect) {
        if (!errors.hasErrors()) {
            try {
                pizzas.update(id, input);
                redirect.addFlashAttribute("successMessage", "Pizza bola upravená.");
                return "redirect:/cook/pizzas";
            } catch (CookPizzaService.FormError error) {
                errors.rejectValue(error.getField(), "invalid", error.getMessage());
            }
        } else {
            pizzas.requireExisting(id);
        }
        return form(model, id);
    }

    @PostMapping("/{id}/retire")
    public String retire(@PathVariable Long id, RedirectAttributes redirect) {
        pizzas.retire(id);
        redirect.addFlashAttribute("successMessage", "Pizza bola vyradená z ponuky.");
        return "redirect:/cook/pizzas";
    }

    @PostMapping("/{id}/restore")
    public String restore(@PathVariable Long id, RedirectAttributes redirect) {
        pizzas.restore(id);
        redirect.addFlashAttribute("successMessage", "Pizza bola vrátená do ponuky.");
        return "redirect:/cook/pizzas";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        pizzas.delete(id);
        redirect.addFlashAttribute("successMessage", "Pizza bola odstránená.");
        return "redirect:/cook/pizzas";
    }

    private String form(Model model, Long id) {
        model.addAttribute("pizzaId", id);
        model.addAttribute("options", pizzas.options());
        return "cook/pizza-form";
    }

    /** Accepts both the Slovak decimal comma and the decimal point. */
    private static final class PriceEditor extends PropertyEditorSupport {
        @Override
        public void setAsText(String text) {
            setValue(text == null || text.isBlank() ? null : new BigDecimal(text.strip().replace(',', '.')));
        }

        @Override
        public String getAsText() {
            return getValue() == null ? "" : getValue().toString();
        }
    }
}
