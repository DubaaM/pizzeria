package sk.ukf.pizzeria.repository;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sk.ukf.pizzeria.entity.Tag;

public interface TagRepository extends JpaRepository<Tag, Long> {
    Optional<Tag> findByName(String name);
    List<Tag> findByDeletedAtIsNullOrderByName();

    /** Returns only the id, so that a later locking read loads the current row and not a cached entity. */
    @Query("select t.id from Tag t where t.name = :name")
    Optional<Long> findIdByName(@Param("name") String name);

    /**
     * Row lock shared by saving a pizza and by editing or deleting its tags. Whichever comes second waits
     * and then sees the committed state, so a pizza cannot be saved with a tag that is just being
     * deleted. The fixed order prevents deadlocks between two pizzas.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Tag t where t.id in :ids order by t.id")
    List<Tag> findAllForUpdate(@Param("ids") Collection<Long> ids);
}
