package sk.ukf.pizzeria.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import sk.ukf.pizzeria.entity.CartItem;

public interface CartItemRepository extends JpaRepository<CartItem, Long> {
}
