package sk.ukf.pizzeria.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import sk.ukf.pizzeria.security.AppPrincipal;

@Controller
public class HomeController {
    @GetMapping("/")
    public String home(@AuthenticationPrincipal AppPrincipal principal, Model model) {
        model.addAttribute("currentUser", principal);
        return "home";
    }
}
