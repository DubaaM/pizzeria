package sk.ukf.pizzeria.dto;

import java.math.BigDecimal;
import java.util.List;

public final class PizzaOffer {
    private PizzaOffer() {}

    public record Tag(Long id, String name) {}

    public record Card(String name, String slug, String imagePath, List<Tag> tags, BigDecimal fromPrice,
                       List<String> ingredients, String badge, List<Variant> variants) {}

    /** One picture in the moving row on the home page. */
    public record Slide(String name, String slug, String imagePath) {}

    public record Variant(Long id, String label, short diameterCm, BigDecimal price) {}

    public record Detail(String name, String slug, String description, String imagePath, List<String> ingredients,
                         List<String> bases, List<Variant> variants, String badge) {}

    public record Listing(String search, Long selectedTag, List<Tag> tags, List<Card> pizzas) {}
}
