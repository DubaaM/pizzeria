package sk.ukf.pizzeria.service;

import java.math.BigDecimal;
import java.net.URI;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import sk.ukf.pizzeria.dto.PizzaOffer;
import sk.ukf.pizzeria.entity.Ingredient;
import sk.ukf.pizzeria.entity.IngredientType;
import sk.ukf.pizzeria.entity.Pizza;
import sk.ukf.pizzeria.entity.PizzaVariant;
import sk.ukf.pizzeria.repository.PizzaRepository;
import sk.ukf.pizzeria.repository.PizzaVariantRepository;
import sk.ukf.pizzeria.repository.TagRepository;

@Service
@Transactional(readOnly = true)
public class PizzaOfferService {
    private final PizzaRepository pizzas;
    private final PizzaVariantRepository variants;
    private final TagRepository tags;

    public PizzaOfferService(PizzaRepository pizzas, PizzaVariantRepository variants, TagRepository tags) {
        this.pizzas = pizzas;
        this.variants = variants;
        this.tags = tags;
    }

    public PizzaOffer.Listing list(String search, String tagId) {
        String normalized = search == null ? "" : search.strip();
        List<PizzaOffer.Tag> availableTags = tags.findByDeletedAtIsNullOrderByName().stream()
            .map(tag -> new PizzaOffer.Tag(tag.getId(), tag.getName())).toList();
        Long selectedTag = parseTag(tagId, availableTags);
        List<Pizza> results = pizzas.searchActive(normalized, selectedTag);
        Map<Long, List<PizzaVariant>> byPizza = loadVariants(results);
        List<PizzaOffer.Card> cards = results.stream()
            .sorted(Comparator.comparing(Pizza::getName, String.CASE_INSENSITIVE_ORDER).thenComparing(Pizza::getId))
            .map(pizza -> new PizzaOffer.Card(pizza.getName(), pizza.getSlug(), localImage(pizza.getImagePath()),
                pizza.getTags().stream().filter(tag -> tag.getDeletedAt() == null)
                    .sorted(Comparator.comparing(tag -> tag.getName(), String.CASE_INSENSITIVE_ORDER))
                    .map(tag -> new PizzaOffer.Tag(tag.getId(), tag.getName())).toList(),
                byPizza.getOrDefault(pizza.getId(), List.of()).stream()
                    .map(PizzaVariant::getPrice).min(BigDecimal::compareTo).orElse(null)))
            .toList();
        return new PizzaOffer.Listing(normalized, selectedTag, availableTags, cards);
    }

    public PizzaOffer.Detail detail(String slug) {
        Pizza pizza = pizzas.findBySlugAndActiveTrueAndDeletedAtIsNull(slug)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        List<Ingredient> ingredients = pizza.getIngredients().stream()
            .sorted(Comparator.comparing(Ingredient::getName, String.CASE_INSENSITIVE_ORDER)).toList();
        List<String> bases = ingredients.stream().filter(ingredient -> ingredient.getType() == IngredientType.BASE_TOMATO
                || ingredient.getType() == IngredientType.BASE_CREAM)
            .map(ingredient -> ingredient.getType() == IngredientType.BASE_TOMATO
                ? "Paradajkový základ" : "Smotanový základ").distinct().toList();
        String badge = ingredients.stream().allMatch(ingredient -> ingredient.getType() == IngredientType.VEGAN
                || ingredient.getType() == IngredientType.BASE_TOMATO) ? "VEGAN"
            : ingredients.stream().noneMatch(ingredient -> ingredient.getType() == IngredientType.MEAT)
                ? "VEGETARIAN" : null;
        List<PizzaOffer.Variant> sizes = variants.findByPizzaIdIn(List.of(pizza.getId())).stream()
            .sorted(Comparator.comparing(PizzaVariant::getSize))
            .map(variant -> new PizzaOffer.Variant(variant.getId(), variant.getSizeLabel(), variant.getDiameterCm(), variant.getPrice()))
            .toList();
        return new PizzaOffer.Detail(pizza.getName(), pizza.getDescription(), localImage(pizza.getImagePath()),
            ingredients.stream().map(Ingredient::getName).toList(), bases, sizes, badge);
    }

    private Map<Long, List<PizzaVariant>> loadVariants(List<Pizza> results) {
        if (results.isEmpty()) {
            return Map.of();
        }
        return variants.findByPizzaIdIn(results.stream().map(Pizza::getId).toList()).stream()
            .collect(Collectors.groupingBy(variant -> variant.getPizza().getId()));
    }

    private static Long parseTag(String value, List<PizzaOffer.Tag> availableTags) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            Long id = Long.valueOf(value.strip());
            return availableTags.stream().anyMatch(tag -> tag.id().equals(id)) ? id : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static String localImage(String imagePath) {
        if (imagePath == null || imagePath.isBlank()) {
            return null;
        }
        String path = imagePath.strip().replace(" ", "%20");
        try {
            URI uri = URI.create(path);
            if (uri.isAbsolute() || uri.getRawAuthority() != null || uri.getRawQuery() != null
                    || uri.getRawFragment() != null || path.contains("\\") || path.startsWith("//")
                    || Arrays.asList(uri.getPath().split("/")).contains("..")
                    || !uri.normalize().equals(uri)) {
                return null;
            }
            return path.startsWith("/") ? path : "/" + path;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
