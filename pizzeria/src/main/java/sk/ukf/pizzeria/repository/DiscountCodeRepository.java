package sk.ukf.pizzeria.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sk.ukf.pizzeria.entity.DiscountCode;

public interface DiscountCodeRepository extends JpaRepository<DiscountCode, Long> {
    Optional<DiscountCode> findByIdAndUserId(Long id, Long userId);
    Optional<DiscountCode> findByCodeAndUserId(String code, Long userId);
    List<DiscountCode> findByUserId(Long userId);
    List<DiscountCode> findByUserIdAndUsedFalseOrderById(Long userId);

    @Modifying
    @Query("update DiscountCode d set d.used = true where d.code = :code and d.user.id = :userId and d.used = false")
    int markUsed(@Param("code") String code, @Param("userId") Long userId);

    @Modifying
    @Query("update DiscountCode d set d.used = false where d.id = :id and d.user.id = :userId")
    int markUnused(@Param("id") Long id, @Param("userId") Long userId);
}
