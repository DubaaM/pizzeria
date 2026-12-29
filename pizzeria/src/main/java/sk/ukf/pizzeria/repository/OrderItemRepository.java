package sk.ukf.pizzeria.repository;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import sk.ukf.pizzeria.entity.OrderItem;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {
    List<OrderItem> findByOrderIdOrderById(Long orderId);
    List<OrderItem> findByOrderIdInOrderById(Collection<Long> orderIds);
}
