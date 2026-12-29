package sk.ukf.pizzeria.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import sk.ukf.pizzeria.dto.CookTagForm;
import sk.ukf.pizzeria.dto.CookTagView;
import sk.ukf.pizzeria.entity.Pizza;
import sk.ukf.pizzeria.entity.Tag;
import sk.ukf.pizzeria.repository.PizzaRepository;
import sk.ukf.pizzeria.repository.TagRepository;

@Service
@PreAuthorize("hasRole('COOK')")
public class CookTagService {
    private final TagRepository tags;
    private final PizzaRepository pizzas;

    public CookTagService(TagRepository tags, PizzaRepository pizzas) {
        this.tags = tags;
        this.pizzas = pizzas;
    }

    @Transactional(readOnly = true)
    public List<CookTagView> list() {
        return tags.findByDeletedAtIsNullOrderByName().stream()
            .map(tag -> new CookTagView(tag.getId(), tag.getName())).toList();
    }

    @Transactional(readOnly = true)
    public CookTagForm editForm(Long id) {
        Tag tag = find(id);
        CookTagForm form = new CookTagForm();
        form.setName(tag.getName());
        return form;
    }

    @Transactional(readOnly = true)
    public void requireExisting(Long id) {
        find(id);
    }

    @Transactional
    public void create(CookTagForm form) {
        // The name is unique among deleted rows too, so a deleted tag is restored instead of inserted again.
        // The lock lets only one of two concurrent requests restore it; the other one gets the duplicate error.
        Tag tag = tags.findIdByName(form.getName())
            .map(id -> tags.findAllForUpdate(List.of(id)).getFirst()).orElseGet(Tag::new);
        if (tag.getId() != null && tag.getDeletedAt() == null) {
            throw new CookPizzaService.FormError("name", "Označenie s týmto názvom už existuje.");
        }
        save(tag, form);
    }

    @Transactional
    public void update(Long id, CookTagForm form) {
        Tag tag = lock(id);
        tags.findIdByName(form.getName()).filter(other -> !other.equals(id)).flatMap(tags::findById)
            .ifPresent(other -> {
                throw new CookPizzaService.FormError("name", other.getDeletedAt() == null
                    ? "Označenie s týmto názvom už existuje."
                    : "Tento názov patrí odstránenému označeniu. Zvoľte iný názov.");
            });
        save(tag, form);
    }

    @Transactional
    public void delete(Long id) {
        Tag tag = lock(id);
        List<Pizza> users = pizzas.findByTags_IdAndDeletedAtIsNullOrderByNameAscIdAsc(id);
        if (!users.isEmpty()) {
            throw new CookPizzaService.FormError("name", "Označenie nemožno odstrániť, používajú ho pizze: "
                + names(users) + ". Najprv ho z nich odoberte.");
        }
        tag.setDeletedAt(LocalDateTime.now());
    }

    private void save(Tag current, CookTagForm form) {
        current.setName(form.getName());
        current.setDeletedAt(null);
        try {
            tags.saveAndFlush(current);
        } catch (DataIntegrityViolationException ex) {
            // The form is already validated, so only a concurrent save of the same unique name can end here.
            throw new CookPizzaService.FormError("name",
                "Označenie s rovnakým názvom práve uložil niekto iný. Skúste to znova.");
        }
    }

    private Tag find(Long id) {
        return tags.findById(id).filter(tag -> tag.getDeletedAt() == null)
            .orElseThrow(CookTagService::notFound);
    }

    /** Must be the first query of the transaction, so that later reads see what the previous lock owner committed. */
    private Tag lock(Long id) {
        return tags.findAllForUpdate(List.of(id)).stream().filter(tag -> tag.getDeletedAt() == null)
            .findFirst().orElseThrow(CookTagService::notFound);
    }

    private static String names(List<Pizza> pizzas) {
        return pizzas.stream().map(Pizza::getName).collect(Collectors.joining(", "));
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
