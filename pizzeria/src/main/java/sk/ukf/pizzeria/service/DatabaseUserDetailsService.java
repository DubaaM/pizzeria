package sk.ukf.pizzeria.service;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sk.ukf.pizzeria.repository.AppUserRepository;
import sk.ukf.pizzeria.security.AppPrincipal;
import sk.ukf.pizzeria.security.EmailNormalizer;

@Service
public class DatabaseUserDetailsService implements UserDetailsService {
    private final AppUserRepository users;

    public DatabaseUserDetailsService(AppUserRepository users) {
        this.users = users;
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        return users.findByEmailIgnoreCase(EmailNormalizer.normalize(email))
            .map(AppPrincipal::new)
            .orElseThrow(() -> new UsernameNotFoundException("User not found"));
    }
}
