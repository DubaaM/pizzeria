package sk.ukf.pizzeria.controller;

import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import sk.ukf.pizzeria.dto.RegistrationForm;
import sk.ukf.pizzeria.service.RegistrationService;

@Controller
public class AuthController {
    private final RegistrationService registration;

    public AuthController(RegistrationService registration) {
        this.registration = registration;
    }

    @GetMapping("/login")
    public String login() {
        return "login";
    }

    @GetMapping("/register")
    public String registrationForm(Model model) {
        model.addAttribute("registrationForm", new RegistrationForm());
        return "register";
    }

    @PostMapping("/register")
    public String register(@Valid @ModelAttribute("registrationForm") RegistrationForm form, BindingResult errors,
            RedirectAttributes redirect) {
        if (!errors.hasFieldErrors("email") && registration.emailExists(form.getEmail())) {
            errors.rejectValue("email", "duplicate", "Tento e-mail je už zaregistrovaný.");
        }
        if (errors.hasErrors()) {
            return "register";
        }
        try {
            registration.register(form);
        } catch (DataIntegrityViolationException ex) {
            if (!registration.emailExists(form.getEmail())) {
                throw ex;
            }
            errors.rejectValue("email", "duplicate", "Tento e-mail je už zaregistrovaný.");
            return "register";
        }
        redirect.addFlashAttribute("successMessage", "Registrácia bola úspešná. Teraz sa môžete prihlásiť.");
        return "redirect:/login";
    }
}
