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
import sk.ukf.pizzeria.dto.CookTagForm;
import sk.ukf.pizzeria.service.CookTagService;
import sk.ukf.pizzeria.service.CookPizzaService;

@Controller
@RequestMapping("/cook/tags")
public class CookTagController {
    private final CookTagService tags;

    public CookTagController(CookTagService tags) {
        this.tags = tags;
    }

    @InitBinder("tagForm")
    void bindForm(WebDataBinder binder) {
        binder.setAllowedFields("name");
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("tags", tags.list());
        return "cook/tags";
    }

    @GetMapping("/new")
    public String newForm(Model model) {
        model.addAttribute("tagForm", new CookTagForm());
        return form(model, null);
    }

    @PostMapping("/new")
    public String create(@Valid @ModelAttribute("tagForm") CookTagForm input, BindingResult errors,
                         Model model, RedirectAttributes redirect) {
        if (!errors.hasErrors()) {
            try {
                tags.create(input);
                redirect.addFlashAttribute("successMessage", "Označenie bolo uložené.");
                return "redirect:/cook/tags";
            } catch (CookPizzaService.FormError error) {
                errors.rejectValue(error.getField(), "invalid", error.getMessage());
            }
        }
        return form(model, null);
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model) {
        model.addAttribute("tagForm", tags.editForm(id));
        return form(model, id);
    }

    @PostMapping("/{id}/edit")
    public String edit(@PathVariable Long id, @Valid @ModelAttribute("tagForm") CookTagForm input,
                       BindingResult errors, Model model, RedirectAttributes redirect) {
        if (!errors.hasErrors()) {
            try {
                tags.update(id, input);
                redirect.addFlashAttribute("successMessage", "Označenie bolo upravené.");
                return "redirect:/cook/tags";
            } catch (CookPizzaService.FormError error) {
                errors.rejectValue(error.getField(), "invalid", error.getMessage());
            }
        } else {
            tags.requireExisting(id);
        }
        return form(model, id);
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        try {
            tags.delete(id);
            redirect.addFlashAttribute("successMessage", "Označenie bolo odstránené.");
        } catch (CookPizzaService.FormError error) {
            redirect.addFlashAttribute("errorMessage", error.getMessage());
        }
        return "redirect:/cook/tags";
    }

    private String form(Model model, Long id) {
        model.addAttribute("tagId", id);
        return "cook/tag-form";
    }
}
