package sk.ukf.pizzeria.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import sk.ukf.pizzeria.entity.OrderItem;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {
}
