package sk.ukf.pizzeria.controller;

import java.util.Optional;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import sk.ukf.pizzeria.security.AppPrincipal;
import sk.ukf.pizzeria.security.StaffHome;
import sk.ukf.pizzeria.service.PizzaOfferService;

@Controller
public class HomeController {
    private final PizzaOfferService offers;

    public HomeController(PizzaOfferService offers) {
        this.offers = offers;
    }

    @GetMapping("/")
    public String home(Authentication authentication, @RequestParam(required = false) String search,
                       @RequestParam(required = false) String tag, Model model, RedirectAttributes redirect) {
        Optional<String> staffHome = StaffHome.of(authentication);
        if (staffHome.isPresent()) return "redirect:" + staffHome.get();
        if (search != null || tag != null) {
            if (search != null) redirect.addAttribute("search", search);
            if (tag != null) redirect.addAttribute("tag", tag);
            return "redirect:/menu";
        }
        model.addAttribute("slides", offers.showcase());
        return "home";
    }

    @GetMapping("/menu")
    public String menu(@AuthenticationPrincipal AppPrincipal principal,
                       @RequestParam(required = false) String search,
                       @RequestParam(required = false) String tag,
                       @RequestHeader(name = "X-Requested-With", required = false) String requestedWith, Model model) {
        model.addAttribute("currentUser", principal);
        model.addAttribute("offer", offers.list(search, tag));
        // menu.js replaces only the cards.
        return "XMLHttpRequest".equals(requestedWith) ? "menu :: results" : "menu";
    }

    @GetMapping("/about")
    public String about() {
        return "about";
    }

    @GetMapping("/contact")
    public String contact(Model model) {
        // The footer leaves out the contact details, because the page itself shows them.
        model.addAttribute("contactPage", true);
        return "contact";
    }

    @GetMapping("/pizza/{slug}")
    public String detail(@PathVariable String slug, Model model) {
        model.addAttribute("pizza", offers.detail(slug));
        return "pizza-detail";
    }
}
