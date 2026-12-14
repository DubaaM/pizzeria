package sk.ukf.pizzeria.security;

import java.util.List;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import sk.ukf.pizzeria.entity.AppUser;

public class AppPrincipal extends User {
    private final Long id;
    private final String fullName;

    public AppPrincipal(AppUser user) {
        super(user.getEmail(), user.getPasswordHash(), user.getEnabled() && user.getDeletedAt() == null,
            true, true, true, List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name())));
        this.id = user.getId();
        this.fullName = user.getFirstName() + " " + user.getLastName();
    }

    public Long getId() {
        return id;
    }

    public String getFullName() {
        return fullName;
    }
}
