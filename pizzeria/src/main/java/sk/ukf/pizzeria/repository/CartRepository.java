package sk.ukf.pizzeria.repository;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import sk.ukf.pizzeria.entity.Cart;

public interface CartRepository extends JpaRepository<Cart, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Cart> findLockedByUserId(Long userId);
    Optional<Cart> findByUserId(Long userId);
    Optional<Cart> findByIdAndUserId(Long id, Long userId);
}
