package sk.ukf.pizzeria.security;

import java.util.Optional;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;

/** The page where an employee works. Customers and visitors have none, they use the public home page. */
public final class StaffHome {
    private StaffHome() {
    }

    public static Optional<String> of(Authentication authentication) {
        if (authentication == null) return Optional.empty();
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            if ("ROLE_COOK".equals(authority.getAuthority())) return Optional.of("/cook/orders");
            if ("ROLE_COURIER".equals(authority.getAuthority())) return Optional.of("/courier");
        }
        return Optional.empty();
    }
}
