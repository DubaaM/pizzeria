package sk.ukf.pizzeria.controller;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import sk.ukf.pizzeria.entity.UserRole;
import sk.ukf.pizzeria.security.AppPrincipal;
import sk.ukf.pizzeria.service.CartService;

/** Number of pizzas in the cart for the page header. Only customers have a cart. */
@ControllerAdvice
public class CartCountAdvice {
    private final CartService cart;

    public CartCountAdvice(CartService cart) {
        this.cart = cart;
    }

    @ModelAttribute("cartCount")
    public Long cartCount(@AuthenticationPrincipal AppPrincipal principal, HttpServletRequest request) {
        // Error pages must be shown even when the database is the thing that failed.
        if (principal == null || request.getDispatcherType() == DispatcherType.ERROR) return null;
        boolean customer = principal.getAuthorities().stream()
            .anyMatch(authority -> ("ROLE_" + UserRole.CUSTOMER).equals(authority.getAuthority()));
        return customer ? cart.count(principal.getId()) : null;
    }
}
