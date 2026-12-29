package sk.ukf.pizzeria.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import sk.ukf.pizzeria.dto.CookOrderView;
import sk.ukf.pizzeria.exception.OrderException;
import sk.ukf.pizzeria.security.AppPrincipal;
import sk.ukf.pizzeria.service.CookOrderService;

@Controller
@RequestMapping("/cook/orders")
public class CookOrderController {
    private final CookOrderService orders;

    public CookOrderController(CookOrderService orders) {
        this.orders = orders;
    }

    @GetMapping
    public String list(@AuthenticationPrincipal AppPrincipal principal, Model model) {
        model.addAttribute("board", orders.board(principal.getId()));
        return "cook/orders";
    }

    /** The same data as the page, read by cook-orders.js every 10 seconds. */
    @GetMapping("/data")
    @ResponseBody
    public CookOrderView.Board data(@AuthenticationPrincipal AppPrincipal principal) {
        return orders.board(principal.getId());
    }

    @PostMapping("/{id}/take")
    public String take(@AuthenticationPrincipal AppPrincipal principal, @PathVariable Long id,
                       RedirectAttributes redirect) {
        try {
            orders.takeOver(principal.getId(), id);
            redirect.addFlashAttribute("successMessage", "Objednávku ste prevzali.");
        } catch (OrderException ex) {
            redirect.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/cook/orders";
    }

    @PostMapping("/{id}/ready")
    public String ready(@AuthenticationPrincipal AppPrincipal principal, @PathVariable Long id,
                        RedirectAttributes redirect) {
        try {
            orders.markReady(principal.getId(), id);
            redirect.addFlashAttribute("successMessage", "Objednávka je pripravená na doručenie.");
        } catch (OrderException ex) {
            redirect.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/cook/orders";
    }
}
