package sk.ukf.pizzeria.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import sk.ukf.pizzeria.exception.OrderException;
import sk.ukf.pizzeria.security.AppPrincipal;
import sk.ukf.pizzeria.service.DeliveryService;

@Controller
@RequestMapping("/courier")
public class CourierController {
    private final DeliveryService deliveries;

    public CourierController(DeliveryService deliveries) {
        this.deliveries = deliveries;
    }

    @GetMapping
    public String list(@AuthenticationPrincipal AppPrincipal principal, Model model) {
        model.addAttribute("mine", deliveries.mine(principal.getId()));
        model.addAttribute("ready", deliveries.ready(principal.getId()));
        return "courier";
    }

    @PostMapping("/orders/{id}/take")
    public String take(@AuthenticationPrincipal AppPrincipal principal, @PathVariable Long id,
                       RedirectAttributes redirect) {
        try {
            deliveries.takeOver(principal.getId(), id);
            redirect.addFlashAttribute("successMessage", "Objednávku ste prevzali.");
        } catch (OrderException ex) {
            redirect.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/courier";
    }

    @PostMapping("/orders/{id}/deliver")
    public String deliver(@AuthenticationPrincipal AppPrincipal principal, @PathVariable Long id,
                          RedirectAttributes redirect) {
        try {
            deliveries.deliver(principal.getId(), id);
            redirect.addFlashAttribute("successMessage", "Objednávka bola doručená.");
        } catch (OrderException ex) {
            redirect.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/courier";
    }
}
