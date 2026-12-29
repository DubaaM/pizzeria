package sk.ukf.pizzeria.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sk.ukf.pizzeria.entity.CartItem;

public interface CartItemRepository extends JpaRepository<CartItem, Long> {
    @EntityGraph(attributePaths = {"pizzaVariant", "pizzaVariant.pizza"})
    List<CartItem> findByCartUserIdOrderById(Long userId);

    /** Returns only ids, so that the locking reads that follow load the current rows and not cached entities. */
    @Query("select distinct i.pizzaVariant.pizza.id from CartItem i where i.cart.user.id = :userId")
    List<Long> findPizzaIds(@Param("userId") Long userId);

    @Query("select coalesce(sum(i.quantity), 0) from CartItem i where i.cart.user.id = :userId")
    long countPieces(@Param("userId") Long userId);

    Optional<CartItem> findByCartUserIdAndPizzaVariantId(Long userId, Long variantId);

    Optional<CartItem> findByIdAndCartUserId(Long id, Long userId);
}
