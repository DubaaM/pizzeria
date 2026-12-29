package sk.ukf.pizzeria.repository;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sk.ukf.pizzeria.entity.Ingredient;

public interface IngredientRepository extends JpaRepository<Ingredient, Long> {
    Optional<Ingredient> findByName(String name);
    List<Ingredient> findByDeletedAtIsNullOrderByName();

    /** Returns only the id, so that a later locking read loads the current row and not a cached entity. */
    @Query("select i.id from Ingredient i where i.name = :name")
    Optional<Long> findIdByName(@Param("name") String name);

    /**
     * Row lock shared by saving a pizza and by editing or deleting its ingredients. Whichever comes second waits
     * and then sees the committed state, so a pizza cannot be saved with an ingredient that is just being
     * deleted or turned into (or from) a base. The fixed order prevents deadlocks between two pizzas.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Ingredient i where i.id in :ids order by i.id")
    List<Ingredient> findAllForUpdate(@Param("ids") Collection<Long> ids);
}
