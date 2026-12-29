package sk.ukf.pizzeria.repository;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sk.ukf.pizzeria.entity.PizzaVariant;

public interface PizzaVariantRepository extends JpaRepository<PizzaVariant, Long> {
    @EntityGraph(attributePaths = {"pizza"})
    List<PizzaVariant> findByPizzaIdIn(Collection<Long> pizzaIds);

    /** Shared lock: prices cannot change until the order is saved, other customers can still order. */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select v from PizzaVariant v where v.pizza.id in :pizzaIds order by v.id")
    List<PizzaVariant> findAllForShare(@Param("pizzaIds") Collection<Long> pizzaIds);
}
