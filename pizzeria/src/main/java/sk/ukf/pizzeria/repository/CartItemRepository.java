package sk.ukf.pizzeria.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import sk.ukf.pizzeria.entity.CartItem;

public interface CartItemRepository extends JpaRepository<CartItem, Long> {
    @EntityGraph(attributePaths = {"pizzaVariant", "pizzaVariant.pizza"})
    List<CartItem> findByCartUserIdOrderById(Long userId);

    Optional<CartItem> findByCartUserIdAndPizzaVariantId(Long userId, Long variantId);

    Optional<CartItem> findByIdAndCartUserId(Long id, Long userId);
}
