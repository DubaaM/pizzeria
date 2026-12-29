package sk.ukf.pizzeria.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sk.ukf.pizzeria.entity.AppUser;
import sk.ukf.pizzeria.entity.CustomerOrder;
import sk.ukf.pizzeria.entity.OrderStatus;

public interface CustomerOrderRepository extends JpaRepository<CustomerOrder, Long> {
    Optional<CustomerOrder> findByIdAndUserId(Long id, Long userId);
    List<CustomerOrder> findByUserId(Long userId);
    List<CustomerOrder> findByStatus(OrderStatus status);
    Optional<CustomerOrder> findByCheckoutTokenAndUserId(String checkoutToken, Long userId);
    List<CustomerOrder> findByUserIdAndDeletedAtIsNullOrderByIdDesc(Long userId);
    Optional<CustomerOrder> findByIdAndUserIdAndDeletedAtIsNull(Long id, Long userId);
    Optional<CustomerOrder> findByIdAndCourierIdAndDeletedAtIsNull(Long id, Long courierId);
    List<CustomerOrder> findByStatusAndCourierIsNullAndDeletedAtIsNullOrderById(OrderStatus status);
    List<CustomerOrder> findByStatusAndCourierIdAndDeletedAtIsNullOrderById(OrderStatus status, Long courierId);

    // Conditional updates: the result is 1 only for the request that really changed the status.
    @Modifying
    @Query("""
        update CustomerOrder o set o.status = CANCELLED
        where o.id = :id and o.user.id = :userId and o.status = NEW and o.deletedAt is null
        """)
    int cancel(@Param("id") Long id, @Param("userId") Long userId);

    @Modifying
    @Query("""
        update CustomerOrder o set o.status = OUT_FOR_DELIVERY, o.courier = :courier
        where o.id = :id and o.status = READY and o.courier is null and o.deletedAt is null
        """)
    int takeOver(@Param("id") Long id, @Param("courier") AppUser courier);

    @Modifying
    @Query("""
        update CustomerOrder o set o.status = DELIVERED
        where o.id = :id and o.courier.id = :courierId and o.status = OUT_FOR_DELIVERY and o.deletedAt is null
        """)
    int deliver(@Param("id") Long id, @Param("courierId") Long courierId);
}
