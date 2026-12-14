package sk.ukf.pizzeria.service;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sk.ukf.pizzeria.dto.RegistrationForm;
import sk.ukf.pizzeria.entity.AppUser;
import sk.ukf.pizzeria.entity.UserRole;
import sk.ukf.pizzeria.repository.AppUserRepository;
import sk.ukf.pizzeria.security.EmailNormalizer;

@Service
public class RegistrationService {
    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;

    public RegistrationService(AppUserRepository users, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    @PreAuthorize("permitAll()")
    @Transactional(readOnly = true)
    public boolean emailExists(String email) {
        return users.existsByEmailIgnoreCase(EmailNormalizer.normalize(email));
    }

    @PreAuthorize("permitAll()")
    @Transactional
    public void register(RegistrationForm form) {
        AppUser user = new AppUser();
        user.setFirstName(form.getFirstName());
        user.setLastName(form.getLastName());
        user.setEmail(EmailNormalizer.normalize(form.getEmail()));
        user.setPasswordHash(passwordEncoder.encode(form.getPassword()));
        user.setRole(UserRole.CUSTOMER);
        users.saveAndFlush(user);
    }
}
