package sk.ukf.pizzeria.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import sk.ukf.pizzeria.security.AppPrincipal;
import sk.ukf.pizzeria.service.PizzaOfferService;

@Controller
public class HomeController {
    private final PizzaOfferService offers;

    public HomeController(PizzaOfferService offers) {
        this.offers = offers;
    }

    @GetMapping("/")
    public String home(@AuthenticationPrincipal AppPrincipal principal,
                       @RequestParam(required = false) String search,
                       @RequestParam(required = false) String tag, Model model) {
        model.addAttribute("currentUser", principal);
        model.addAttribute("offer", offers.list(search, tag));
        return "home";
    }

    @GetMapping("/pizza/{slug}")
    public String detail(@PathVariable String slug, Model model) {
        model.addAttribute("pizza", offers.detail(slug));
        return "pizza-detail";
    }
}
