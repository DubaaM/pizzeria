package sk.ukf.pizzeria.service;

import java.math.BigDecimal;
import java.text.Collator;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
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
        // The cheapest first, by the price shown on the card. Pizzas without a price are last.
        List<PizzaOffer.Card> cards = cards(results).stream()
            .sorted(Comparator.comparing(PizzaOffer.Card::fromPrice, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(PizzaOffer.Card::name, Collator.getInstance(Locale.of("sk", "SK")))
                .thenComparing(PizzaOffer.Card::slug)).toList();
        return new PizzaOffer.Listing(normalized, selectedTag, availableTags, cards);
    }

    /** The whole offer for the home page. One query: the relations are lazy and are not read here. */
    public List<PizzaOffer.Slide> showcase() {
        return pizzas.findByActiveTrueAndDeletedAtIsNullOrderById().stream()
            .map(pizza -> new PizzaOffer.Slide(pizza.getName(), pizza.getSlug(), PizzaImagePath.normalize(pizza.getImagePath())))
            .toList();
    }

    private List<PizzaOffer.Card> cards(List<Pizza> results) {
        Map<Long, List<PizzaVariant>> byPizza = loadVariants(results);
        return results.stream().map(pizza -> new PizzaOffer.Card(pizza.getName(), pizza.getSlug(), PizzaImagePath.normalize(pizza.getImagePath()),
                pizza.getTags().stream().filter(tag -> tag.getDeletedAt() == null)
                    .sorted(Comparator.comparing(tag -> tag.getName(), String.CASE_INSENSITIVE_ORDER))
                    .map(tag -> new PizzaOffer.Tag(tag.getId(), tag.getName())).toList(),
                byPizza.getOrDefault(pizza.getId(), List.of()).stream()
                    .map(PizzaVariant::getPrice).min(BigDecimal::compareTo).orElse(null),
                pizza.getIngredients().stream().filter(ingredient -> !isBase(ingredient)).map(Ingredient::getName)
                    .sorted(String.CASE_INSENSITIVE_ORDER).toList(),
                // Nothing is known about a pizza without ingredients, so it must not be called vegan.
                pizza.getIngredients().isEmpty() ? null : badge(pizza.getIngredients()),
                sizes(byPizza.getOrDefault(pizza.getId(), List.of()))))
            .toList();
    }

    public PizzaOffer.Detail detail(String slug) {
        Pizza pizza = pizzas.findBySlugAndActiveTrueAndDeletedAtIsNull(slug)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        List<Ingredient> ingredients = pizza.getIngredients().stream()
            .sorted(Comparator.comparing(Ingredient::getName, String.CASE_INSENSITIVE_ORDER)).toList();
        List<String> bases = ingredients.stream().filter(PizzaOfferService::isBase)
            .map(ingredient -> ingredient.getType() == IngredientType.BASE_TOMATO
                ? "Paradajkový základ" : "Smotanový základ").distinct().toList();
        List<PizzaOffer.Variant> sizes = sizes(variants.findByPizzaIdIn(List.of(pizza.getId())));
        return new PizzaOffer.Detail(pizza.getName(), pizza.getSlug(), pizza.getDescription(), PizzaImagePath.normalize(pizza.getImagePath()),
            ingredients.stream().map(Ingredient::getName).toList(), bases, sizes, badge(ingredients));
    }

    private static List<PizzaOffer.Variant> sizes(List<PizzaVariant> variants) {
        return variants.stream().sorted(Comparator.comparing(PizzaVariant::getSize))
            .map(variant -> new PizzaOffer.Variant(variant.getId(), variant.getSizeLabel(), variant.getDiameterCm(), variant.getPrice()))
            .toList();
    }

    private static boolean isBase(Ingredient ingredient) {
        return ingredient.getType() == IngredientType.BASE_TOMATO || ingredient.getType() == IngredientType.BASE_CREAM;
    }

    private static String badge(Collection<Ingredient> ingredients) {
        return ingredients.stream().allMatch(ingredient -> ingredient.getType() == IngredientType.VEGAN
                || ingredient.getType() == IngredientType.BASE_TOMATO) ? "VEGAN"
            : ingredients.stream().noneMatch(ingredient -> ingredient.getType() == IngredientType.MEAT)
                ? "VEGETARIAN" : null;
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

}
