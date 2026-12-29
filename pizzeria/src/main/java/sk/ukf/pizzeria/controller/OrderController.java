package sk.ukf.pizzeria.controller;

import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import sk.ukf.pizzeria.dto.CartView;
import sk.ukf.pizzeria.dto.CheckoutForm;
import sk.ukf.pizzeria.exception.OrderException;
import sk.ukf.pizzeria.security.AppPrincipal;
import sk.ukf.pizzeria.service.CartService;
import sk.ukf.pizzeria.service.DiscountService;
import sk.ukf.pizzeria.service.OrderService;

@Controller
public class OrderController {
    private final CartService cart;
    private final OrderService orders;
    private final DiscountService discounts;

    public OrderController(CartService cart, OrderService orders, DiscountService discounts) {
        this.cart = cart;
        this.orders = orders;
        this.discounts = discounts;
    }

    @GetMapping("/orders/checkout")
    public String checkout(@AuthenticationPrincipal AppPrincipal principal, Model model) {
        CheckoutForm form = new CheckoutForm();
        form.setName(principal.getFullName());
        form.setEmail(principal.getUsername());
        form.setCheckoutToken(UUID.randomUUID().toString());
        model.addAttribute("checkoutForm", form);
        return checkoutPage(principal, cart.get(principal.getId()), model);
    }

    @PostMapping("/orders/checkout")
    public String place(@AuthenticationPrincipal AppPrincipal principal,
                        @Valid @ModelAttribute("checkoutForm") CheckoutForm form, BindingResult errors,
                        Model model, RedirectAttributes redirect) {
        if (!errors.hasErrors()) {
            try {
                Long id = orders.place(principal.getId(), form);
                redirect.addFlashAttribute("successMessage", "Objednávka bola prijatá.");
                return "redirect:/orders/" + id;
            } catch (OrderException ex) {
                errors.reject("cart", ex.getMessage());
            }
        }
        CartView current = cart.get(principal.getId());
        // The page is shown again with current prices, so a change must be announced next to any other error.
        if (!errors.hasGlobalErrors() && !current.snapshot().equals(form.getConfirmedCart())) {
            errors.reject("cart", OrderService.CART_CHANGED);
        }
        return checkoutPage(principal, current, model);
    }

    private String checkoutPage(AppPrincipal principal, CartView current, Model model) {
        model.addAttribute("cart", current);
        model.addAttribute("discounts", discounts.options(principal.getId(), current.total()));
        return "checkout";
    }

    @PostMapping("/orders/{id}/cancel")
    public String cancel(@AuthenticationPrincipal AppPrincipal principal, @PathVariable Long id,
                         RedirectAttributes redirect) {
        try {
            orders.cancel(principal.getId(), id);
            redirect.addFlashAttribute("successMessage", "Objednávka bola zrušená.");
        } catch (OrderException ex) {
            redirect.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/orders/" + id;
    }

    @GetMapping("/orders")
    public String list(@AuthenticationPrincipal AppPrincipal principal, Model model) {
        model.addAttribute("orders", orders.list(principal.getId()));
        return "orders";
    }

    @GetMapping("/orders/{id}")
    public String detail(@AuthenticationPrincipal AppPrincipal principal, @PathVariable Long id, Model model) {
        model.addAttribute("order", orders.get(principal.getId(), id));
        return "order-detail";
    }
}
