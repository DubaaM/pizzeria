package sk.ukf.pizzeria.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import sk.ukf.pizzeria.entity.PizzaVariant;

public interface PizzaVariantRepository extends JpaRepository<PizzaVariant, Long> {
}
