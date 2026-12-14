package sk.ukf.pizzeria.service;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import sk.ukf.pizzeria.dto.ProfileView;
import sk.ukf.pizzeria.entity.AppUser;
import sk.ukf.pizzeria.repository.AppUserRepository;

@Service
public class ProfileService {
    private final AppUserRepository users;
    private final PasswordEncoder passwords;

    public ProfileService(AppUserRepository users, PasswordEncoder passwords) {
        this.users = users;
        this.passwords = passwords;
    }

    @PreAuthorize("isAuthenticated() and #userId == principal.id")
    @Transactional(readOnly = true)
    public ProfileView getProfile(Long userId) {
        AppUser user = users.findByIdAndEnabledTrueAndDeletedAtIsNull(userId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return new ProfileView(user.getFirstName(), user.getLastName(), user.getEmail(), user.getRole().name());
    }

    @PreAuthorize("isAuthenticated() and #userId == principal.id")
    @Transactional
    public boolean changePassword(Long userId, String oldPassword, String newPassword) {
        AppUser user = users.findLockedByIdAndEnabledTrueAndDeletedAtIsNull(userId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!passwords.matches(oldPassword, user.getPasswordHash())) {
            return false;
        }
        user.setPasswordHash(passwords.encode(newPassword));
        return true;
    }
}
