package sk.ukf.pizzeria.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import sk.ukf.pizzeria.dto.CookPizzaForm;
import sk.ukf.pizzeria.dto.CookPizzaView;
import sk.ukf.pizzeria.entity.Ingredient;
import sk.ukf.pizzeria.entity.IngredientType;
import sk.ukf.pizzeria.entity.Pizza;
import sk.ukf.pizzeria.entity.PizzaSize;
import sk.ukf.pizzeria.entity.PizzaVariant;
import sk.ukf.pizzeria.entity.Tag;
import sk.ukf.pizzeria.repository.IngredientRepository;
import sk.ukf.pizzeria.repository.PizzaRepository;
import sk.ukf.pizzeria.repository.PizzaVariantRepository;
import sk.ukf.pizzeria.repository.TagRepository;

@Service
@PreAuthorize("hasRole('COOK')")
public class CookPizzaService {
    private final PizzaRepository pizzas;
    private final PizzaVariantRepository variants;
    private final IngredientRepository ingredients;
    private final TagRepository tags;

    public CookPizzaService(PizzaRepository pizzas, PizzaVariantRepository variants,
                            IngredientRepository ingredients, TagRepository tags) {
        this.pizzas = pizzas;
        this.variants = variants;
        this.ingredients = ingredients;
        this.tags = tags;
    }

    @Transactional(readOnly = true)
    public List<CookPizzaView> list() {
        return pizzas.findByDeletedAtIsNullOrderByNameAscIdAsc().stream()
            .map(p -> new CookPizzaView(p.getId(), p.getName(), p.getActive())).toList();
    }

    @Transactional(readOnly = true)
    public CookPizzaView.Options options() {
        return new CookPizzaView.Options(
            ingredients.findByDeletedAtIsNullOrderByName().stream()
                .map(i -> new CookPizzaView.Option(i.getId(), i.getName())).toList(),
            tags.findByDeletedAtIsNullOrderByName().stream()
                .map(t -> new CookPizzaView.Option(t.getId(), t.getName())).toList());
    }

    @Transactional(readOnly = true)
    public CookPizzaForm editForm(Long id) {
        Pizza pizza = pizzas.findWithRelationsByIdAndDeletedAtIsNull(id).orElseThrow(CookPizzaService::notFound);
        CookPizzaForm form = new CookPizzaForm();
        form.setName(pizza.getName());
        form.setDescription(pizza.getDescription());
        form.setImagePath(pizza.getImagePath());
        form.setIngredientIds(pizza.getIngredients().stream().filter(i -> i.getDeletedAt() == null)
            .map(Ingredient::getId).toList());
        form.setTagIds(pizza.getTags().stream().filter(t -> t.getDeletedAt() == null).map(Tag::getId).toList());
        for (PizzaVariant variant : variants.findByPizzaIdIn(List.of(id))) {
            switch (variant.getSize()) {
                case SMALL -> form.setSmallPrice(variant.getPrice());
                case MEDIUM -> form.setMediumPrice(variant.getPrice());
                case LARGE -> form.setLargePrice(variant.getPrice());
            }
        }
        return form;
    }

    @Transactional(readOnly = true)
    public void requireExisting(Long id) {
        find(id);
    }

    @Transactional
    public void create(CookPizzaForm form) {
        save(null, form);
    }

    @Transactional
    public void update(Long id, CookPizzaForm form) {
        save(find(id), form);
    }

    @Transactional
    public void retire(Long id) {
        find(id).setActive(false);
    }

    @Transactional
    public void restore(Long id) {
        find(id).setActive(true);
    }

    @Transactional
    public void delete(Long id) {
        Pizza pizza = find(id);
        pizza.setActive(false);
        pizza.setDeletedAt(LocalDateTime.now());
    }

    private void save(Pizza current, CookPizzaForm form) {
        String name = form.getName().strip();
        List<Pizza> matches = pizzas.findByNameIgnoreCase(name).stream()
            .filter(p -> current == null || !p.getId().equals(current.getId())).toList();
        if (matches.stream().anyMatch(p -> p.getDeletedAt() == null)) {
            throw new FormError("name", "Pizza s týmto názvom už existuje.");
        }
        if (current != null && !matches.isEmpty() || matches.size() > 1) {
            throw new FormError("name", "Tento názov patrí odstránenej pizzi. Zvoľte iný názov.");
        }

        Set<Long> ingredientIds = distinctIds(form.getIngredientIds(), "ingredientIds");
        Set<Long> tagIds = distinctIds(form.getTagIds(), "tagIds");
        // Locked until commit: nobody can delete them or change their type between this check and the save.
        List<Ingredient> selectedIngredients = ingredients.findAllForUpdate(ingredientIds);
        List<Tag> selectedTags = tags.findAllForUpdate(tagIds);
        if (selectedIngredients.size() != ingredientIds.size()
                || selectedIngredients.stream().anyMatch(i -> i.getDeletedAt() != null)) {
            throw new FormError("ingredientIds", "Vyberte iba dostupné ingrediencie.");
        }
        if (selectedTags.size() != tagIds.size() || selectedTags.stream().anyMatch(t -> t.getDeletedAt() != null)) {
            throw new FormError("tagIds", "Vyberte iba dostupné označenia.");
        }
        long baseCount = selectedIngredients.stream().filter(i -> i.getType() == IngredientType.BASE_TOMATO
            || i.getType() == IngredientType.BASE_CREAM).count();
        if (baseCount != 1) throw new FormError("ingredientIds", "Vyberte práve jeden základ pizze.");

        String image = PizzaImagePath.normalize(form.getImagePath());
        if (form.getImagePath() != null && !form.getImagePath().isBlank()
                && (image == null || image.length() > 255)) {
            throw new FormError("imagePath", "Zadajte platnú lokálnu cestu alebo adresu HTTP či HTTPS.");
        }
        Map<PizzaSize, BigDecimal> prices = new EnumMap<>(PizzaSize.class);
        prices.put(PizzaSize.SMALL, price(form.getSmallPrice(), "smallPrice"));
        prices.put(PizzaSize.MEDIUM, price(form.getMediumPrice(), "mediumPrice"));
        prices.put(PizzaSize.LARGE, price(form.getLargePrice(), "largePrice"));

        Pizza pizza = current;
        if (pizza == null) {
            if (matches.isEmpty()) {
                pizza = new Pizza();
                pizza.setSlug(uniqueSlug(name));
            } else {
                pizza = matches.getFirst();
                pizza.setDeletedAt(null);
                pizza.setActive(true);
            }
        }
        pizza.setName(name);
        pizza.setDescription(form.getDescription() == null || form.getDescription().isBlank()
            ? null : form.getDescription().strip());
        pizza.setImagePath(image);
        pizza.setIngredients(new HashSet<>(selectedIngredients));
        pizza.setTags(new HashSet<>(selectedTags));
        try {
            pizza = pizzas.saveAndFlush(pizza);
        } catch (DataIntegrityViolationException ex) {
            // Only a new pizza writes a slug, so only an insert can lose the race for a unique one.
            if (pizza.getId() != null) throw ex;
            throw new FormError("name", "Pizzu s rovnakým alebo podobným názvom práve uložil niekto iný. Skúste to znova.");
        }

        Map<PizzaSize, PizzaVariant> existing = variants.findByPizzaIdIn(List.of(pizza.getId())).stream()
            .collect(Collectors.toMap(PizzaVariant::getSize, Function.identity()));
        for (PizzaSize size : PizzaSize.values()) {
            PizzaVariant variant = existing.get(size);
            if (variant == null) {
                variant = new PizzaVariant();
                variant.setPizza(pizza);
                variant.setSize(size);
                switch (size) {
                    case SMALL -> { variant.setSizeLabel("Malá"); variant.setDiameterCm((short) 25); }
                    case MEDIUM -> { variant.setSizeLabel("Stredná"); variant.setDiameterCm((short) 32); }
                    case LARGE -> { variant.setSizeLabel("Veľká"); variant.setDiameterCm((short) 40); }
                }
            }
            variant.setPrice(prices.get(size));
            variants.save(variant);
        }
    }

    private Pizza find(Long id) {
        return pizzas.findByIdAndDeletedAtIsNull(id)
            .orElseThrow(CookPizzaService::notFound);
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    private static Set<Long> distinctIds(List<Long> ids, String field) {
        if (ids == null) return Set.of();
        Set<Long> result = new HashSet<>(ids);
        if (result.contains(null) || result.size() != ids.size()) {
            throw new FormError(field, "Neplatný výber.");
        }
        return result;
    }

    private static BigDecimal price(BigDecimal value, String field) {
        if (value == null) throw new FormError(field, "Zadajte cenu.");
        BigDecimal rounded = value.setScale(2, RoundingMode.HALF_UP);
        if (rounded.signum() <= 0 || rounded.compareTo(new BigDecimal("999999.99")) > 0) {
            throw new FormError(field, "Cena po zaokrúhlení musí byť od 0,01 do 999999,99 €.");
        }
        return rounded;
    }

    private String uniqueSlug(String name) {
        String base = Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
            .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        if (base.isEmpty()) base = "pizza";
        if (base.length() > 120) base = base.substring(0, 120).replaceAll("-+$", "");
        String slug = base;
        for (int suffix = 2; pizzas.existsBySlug(slug); suffix++) slug = base + "-" + suffix;
        return slug;
    }

    public static class FormError extends RuntimeException {
        private final String field;
        public FormError(String field, String message) { super(message); this.field = field; }
        public String getField() { return field; }
    }
}
