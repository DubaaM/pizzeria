package sk.ukf.pizzeria.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import sk.ukf.pizzeria.entity.DiscountCode;

public interface DiscountCodeRepository extends JpaRepository<DiscountCode, Long> {
    Optional<DiscountCode> findByIdAndUserId(Long id, Long userId);
    Optional<DiscountCode> findByCodeAndUserId(String code, Long userId);
    List<DiscountCode> findByUserId(Long userId);
}
