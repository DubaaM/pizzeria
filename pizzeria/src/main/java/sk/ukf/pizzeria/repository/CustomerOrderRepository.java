package sk.ukf.pizzeria.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import sk.ukf.pizzeria.entity.CustomerOrder;
import sk.ukf.pizzeria.entity.OrderStatus;

public interface CustomerOrderRepository extends JpaRepository<CustomerOrder, Long> {
    Optional<CustomerOrder> findByIdAndUserId(Long id, Long userId);
    List<CustomerOrder> findByUserId(Long userId);
    List<CustomerOrder> findByStatus(OrderStatus status);
    Optional<CustomerOrder> findByCheckoutTokenAndUserId(String checkoutToken, Long userId);
    List<CustomerOrder> findByUserIdAndDeletedAtIsNullOrderByIdDesc(Long userId);
    Optional<CustomerOrder> findByIdAndUserIdAndDeletedAtIsNull(Long id, Long userId);
}
