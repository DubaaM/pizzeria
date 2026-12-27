package sk.ukf.pizzeria.repository;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import sk.ukf.pizzeria.entity.PizzaVariant;

public interface PizzaVariantRepository extends JpaRepository<PizzaVariant, Long> {
    @EntityGraph(attributePaths = {"pizza"})
    List<PizzaVariant> findByPizzaIdIn(Collection<Long> pizzaIds);
}
