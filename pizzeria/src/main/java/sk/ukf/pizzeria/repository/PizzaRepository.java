package sk.ukf.pizzeria.repository;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sk.ukf.pizzeria.entity.Pizza;

public interface PizzaRepository extends JpaRepository<Pizza, Long> {
    Optional<Pizza> findBySlug(String slug);
    @EntityGraph(attributePaths = {"ingredients"})
    Optional<Pizza> findBySlugAndActiveTrueAndDeletedAtIsNull(String slug);
    boolean existsBySlug(String slug);
    List<Pizza> findByActiveTrueAndDeletedAtIsNull();
    List<Pizza> findByDeletedAtIsNullOrderByNameAscIdAsc();
    List<Pizza> findByNameIgnoreCase(String name);
    Optional<Pizza> findByIdAndDeletedAtIsNull(Long id);
    List<Pizza> findByIngredients_IdAndDeletedAtIsNullOrderByNameAscIdAsc(Long ingredientId);
    List<Pizza> findByTags_IdAndDeletedAtIsNullOrderByNameAscIdAsc(Long tagId);
    @EntityGraph(attributePaths = {"ingredients", "tags"})
    Optional<Pizza> findWithRelationsByIdAndDeletedAtIsNull(Long id);

    default List<Pizza> searchActive(String name, Long tagId) {
        String filter = null;
        if (name != null && !name.isBlank()) {
            filter = name.strip().replace("!", "!!").replace("%", "!%").replace("_", "!_");
        }
        return searchActiveFiltered(filter, tagId);
    }

    /** The collation ignores case and accents. In the one of the tables Š and S are different letters. */
    @EntityGraph(attributePaths = {"tags", "ingredients"})
    @Query("""
        select distinct p from Pizza p
        left join p.tags t
        where p.active = true and p.deletedAt is null
          and (:name is null or collate(p.name as utf8mb4_0900_ai_ci) like concat('%', :name, '%') escape '!')
          and (:tagId is null or t.id = :tagId)
        """)
    List<Pizza> searchActiveFiltered(@Param("name") String name, @Param("tagId") Long tagId);

    @Query("select p.id from Pizza p where p.active = true and p.deletedAt is null order by p.id")
    List<Long> findActiveIds(Limit limit);

    /** Relations are read in the same query. The limit is applied before, in findActiveIds. */
    @EntityGraph(attributePaths = {"tags", "ingredients"})
    List<Pizza> findByIdInAndActiveTrueAndDeletedAtIsNullOrderById(Collection<Long> ids);

    /** Shared lock: the pizza cannot be retired or deleted until the order is saved. */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select p from Pizza p where p.id in :ids order by p.id")
    List<Pizza> findAllForShare(@Param("ids") Collection<Long> ids);
}
