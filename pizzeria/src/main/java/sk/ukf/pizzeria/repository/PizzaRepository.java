package sk.ukf.pizzeria.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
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

    @EntityGraph(attributePaths = {"tags"})
    @Query("""
        select distinct p from Pizza p
        left join p.tags t
        where p.active = true and p.deletedAt is null
          and (:name is null or lower(p.name) like lower(concat('%', :name, '%')) escape '!')
          and (:tagId is null or t.id = :tagId)
        """)
    List<Pizza> searchActiveFiltered(@Param("name") String name, @Param("tagId") Long tagId);
}
