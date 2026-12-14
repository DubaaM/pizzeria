package sk.ukf.pizzeria.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import sk.ukf.pizzeria.entity.AppUser;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {
    Optional<AppUser> findByEmail(String email);
    Optional<AppUser> findByEmailIgnoreCase(String email);
    boolean existsByEmail(String email);
    boolean existsByEmailIgnoreCase(String email);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AppUser> findLockedByIdAndEnabledTrueAndDeletedAtIsNull(Long id);
    Optional<AppUser> findByIdAndEnabledTrueAndDeletedAtIsNull(Long id);
}
