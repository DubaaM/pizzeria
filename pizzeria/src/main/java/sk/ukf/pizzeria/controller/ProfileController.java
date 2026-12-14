package sk.ukf.pizzeria.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import sk.ukf.pizzeria.dto.PasswordChangeForm;
import sk.ukf.pizzeria.security.AppPrincipal;
import sk.ukf.pizzeria.service.ProfileService;

@Controller
public class ProfileController {
    private final ProfileService profiles;

    public ProfileController(ProfileService profiles) {
        this.profiles = profiles;
    }

    @GetMapping("/profile")
    public String profile(@AuthenticationPrincipal AppPrincipal principal, Model model) {
        model.addAttribute("profile", profiles.getProfile(principal.getId()));
        model.addAttribute("passwordChangeForm", new PasswordChangeForm());
        return "profile";
    }

    @PostMapping("/profile/password")
    public String changePassword(@AuthenticationPrincipal AppPrincipal principal,
            @Valid @ModelAttribute("passwordChangeForm") PasswordChangeForm form, BindingResult errors,
            Model model, HttpServletRequest request, HttpServletResponse response, RedirectAttributes redirect) {
        if (!errors.hasErrors() && !profiles.changePassword(principal.getId(), form.getOldPassword(), form.getNewPassword())) {
            errors.rejectValue("oldPassword", "incorrect", "Súčasné heslo nie je správne.");
        }
        if (errors.hasErrors()) {
            model.addAttribute("profile", profiles.getProfile(principal.getId()));
            return "profile";
        }
        new SecurityContextLogoutHandler().logout(request, response, SecurityContextHolder.getContext().getAuthentication());
        redirect.addFlashAttribute("successMessage", "Heslo bolo zmenené. Prihláste sa znova.");
        return "redirect:/login";
    }
}
