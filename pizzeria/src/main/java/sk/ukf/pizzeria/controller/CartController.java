package sk.ukf.pizzeria.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import sk.ukf.pizzeria.security.AppPrincipal;
import sk.ukf.pizzeria.service.CartService;

@Controller
public class CartController {
    private final CartService cart;

    public CartController(CartService cart) {
        this.cart = cart;
    }

    @GetMapping("/cart")
    public String cart(@AuthenticationPrincipal AppPrincipal principal, Model model) {
        model.addAttribute("cart", cart.get(principal.getId()));
        return "cart";
    }

    @PostMapping("/cart/items")
    public String add(@AuthenticationPrincipal AppPrincipal principal, @RequestParam Long variantId,
                      @RequestParam int quantity, RedirectAttributes redirect) {
        try {
            cart.add(principal.getId(), variantId, quantity);
            redirect.addFlashAttribute("successMessage", "Pizza bola pridaná do košíka.");
        } catch (IllegalArgumentException ex) {
            redirect.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/cart";
    }

    @PostMapping("/cart/items/{id}")
    public String update(@AuthenticationPrincipal AppPrincipal principal, @PathVariable Long id,
                         @RequestParam int quantity, RedirectAttributes redirect) {
        try {
            cart.update(principal.getId(), id, quantity);
            redirect.addFlashAttribute("successMessage", "Košík bol aktualizovaný.");
        } catch (IllegalArgumentException ex) {
            redirect.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/cart";
    }

    @PostMapping("/cart/items/{id}/remove")
    public String remove(@AuthenticationPrincipal AppPrincipal principal, @PathVariable Long id,
                         RedirectAttributes redirect) {
        cart.remove(principal.getId(), id);
        redirect.addFlashAttribute("successMessage", "Položka bola odstránená.");
        return "redirect:/cart";
    }
}
