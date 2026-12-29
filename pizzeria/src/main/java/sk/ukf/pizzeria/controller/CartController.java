package sk.ukf.pizzeria.controller;

import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import sk.ukf.pizzeria.dto.CartAdded;
import sk.ukf.pizzeria.dto.CartPrice;
import sk.ukf.pizzeria.dto.CartUpdate;
import sk.ukf.pizzeria.dto.CartView;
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

    /** Price shown in the size window of mini-cart.js. */
    @GetMapping("/cart/price")
    @ResponseBody
    public ResponseEntity<?> price(@AuthenticationPrincipal AppPrincipal principal, @RequestParam Long variantId,
                                   @RequestParam int quantity) {
        try {
            return ResponseEntity.ok(CartPrice.of(cart.price(principal.getId(), variantId, quantity)));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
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

    /** The same for mini-cart.js, which stays on the page. */
    @PostMapping(value = "/cart/items", headers = "X-Requested-With=XMLHttpRequest")
    @ResponseBody
    public ResponseEntity<?> addInPlace(@AuthenticationPrincipal AppPrincipal principal, @RequestParam Long variantId,
                                        @RequestParam int quantity) {
        Long id;
        try {
            id = cart.add(principal.getId(), variantId, quantity);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
        CartView current = cart.get(principal.getId());
        return ResponseEntity.of(current.items().stream().filter(item -> item.id().equals(id)).findFirst()
            .map(item -> CartAdded.of(item, current)));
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

    /** The same change for cart.js, which needs the new sums instead of a whole page. */
    @PostMapping(value = "/cart/items/{id}", headers = "X-Requested-With=XMLHttpRequest")
    @ResponseBody
    public ResponseEntity<?> updateInPlace(@AuthenticationPrincipal AppPrincipal principal, @PathVariable Long id,
                                           @RequestParam int quantity) {
        try {
            cart.update(principal.getId(), id, quantity);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
        CartView current = cart.get(principal.getId());
        return ResponseEntity.of(current.items().stream().filter(item -> item.id().equals(id)).findFirst()
            .map(item -> CartUpdate.of(item, current)));
    }

    @PostMapping("/cart/items/{id}/remove")
    public String remove(@AuthenticationPrincipal AppPrincipal principal, @PathVariable Long id,
                         RedirectAttributes redirect) {
        cart.remove(principal.getId(), id);
        redirect.addFlashAttribute("successMessage", "Položka bola odstránená.");
        return "redirect:/cart";
    }
}
