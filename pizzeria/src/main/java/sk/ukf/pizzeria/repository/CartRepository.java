package sk.ukf.pizzeria.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import sk.ukf.pizzeria.entity.Cart;

public interface CartRepository extends JpaRepository<Cart, Long> {
    Optional<Cart> findByUserId(Long userId);
    Optional<Cart> findByIdAndUserId(Long id, Long userId);
}
