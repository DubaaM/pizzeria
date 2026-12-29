package sk.ukf.pizzeria;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import sk.ukf.pizzeria.dto.PizzaOffer;
import sk.ukf.pizzeria.entity.Ingredient;
import sk.ukf.pizzeria.entity.IngredientType;
import sk.ukf.pizzeria.entity.Pizza;
import sk.ukf.pizzeria.entity.PizzaSize;
import sk.ukf.pizzeria.entity.PizzaVariant;
import sk.ukf.pizzeria.entity.Tag;
import sk.ukf.pizzeria.repository.PizzaRepository;
import sk.ukf.pizzeria.repository.PizzaVariantRepository;
import sk.ukf.pizzeria.repository.TagRepository;
import sk.ukf.pizzeria.service.PizzaOfferService;

class PizzaOfferServiceTests {
    private final PizzaRepository pizzas = mock(PizzaRepository.class);
    private final PizzaVariantRepository variants = mock(PizzaVariantRepository.class);
    private final TagRepository tags = mock(TagRepository.class);
    private final PizzaOfferService service = new PizzaOfferService(pizzas, variants, tags);
    private Pizza pizza;

    @BeforeEach
    void setUp() {
        pizza = new Pizza();
        ReflectionTestUtils.setField(pizza, "id", 1L);
        pizza.setName("Margherita");
        pizza.setSlug("margherita");
        when(tags.findByDeletedAtIsNullOrderByName()).thenReturn(List.of(tag(2L, "Klasická")));
    }

    @Test
    void trimsSearchCombinesKnownTagAndCalculatesCheapestVariant() {
        pizza.setTags(Set.of(tag(2L, "Klasická")));
        pizza.setImagePath("images/pizza.png");
        when(pizzas.searchActive("MAR", 2L)).thenReturn(List.of(pizza));
        when(variants.findByPizzaIdIn(List.of(1L))).thenReturn(List.of(
            variant(PizzaSize.LARGE, "Veľká", "11.00"), variant(PizzaSize.SMALL, "Malá", "7.50")));
        PizzaOffer.Listing result = service.list("  MAR  ", "2");
        assertEquals("MAR", result.search());
        assertEquals(2L, result.selectedTag());
        assertEquals(new BigDecimal("7.50"), result.pizzas().getFirst().fromPrice());
        assertEquals("/images/pizza.png", result.pizzas().getFirst().imagePath());
        assertEquals("Klasická", result.pizzas().getFirst().tags().getFirst().name());
    }

    @Test
    void sortsByTheLowestPriceThenByName() {
        List<Pizza> found = new java.util.ArrayList<>();
        for (String name : List.of("Bez ceny", "Zeleninová", "Šunková", "Drahá", "Cibuľová", "Lacná")) {
            Pizza next = new Pizza();
            ReflectionTestUtils.setField(next, "id", 10L + found.size());
            next.setName(name);
            next.setSlug(name);
            found.add(next);
        }
        when(pizzas.searchActive("", null)).thenReturn(found);
        when(variants.findByPizzaIdIn(List.of(10L, 11L, 12L, 13L, 14L, 15L))).thenReturn(List.of(
            variantOf(found.get(1), "8.00"), variantOf(found.get(2), "12.00"), variantOf(found.get(2), "8.0"),
            variantOf(found.get(3), "10.50"), variantOf(found.get(4), "8.00"), variantOf(found.get(5), "7.00")));
        assertEquals(List.of("Lacná", "Cibuľová", "Šunková", "Zeleninová", "Drahá", "Bez ceny"),
            service.list("", null).pizzas().stream().map(PizzaOffer.Card::name).toList());
    }

    private PizzaVariant variantOf(Pizza owner, String price) {
        PizzaVariant variant = variant(PizzaSize.SMALL, "Malá", price);
        variant.setPizza(owner);
        return variant;
    }

    @Test
    void invalidUnknownAndDeletedTagsAreIgnored() {
        for (String id : List.of("abc", "999", "-1", "999999999999999999999999")) {
            assertNull(service.list(" ", id).selectedTag());
        }
        Tag deleted = tag(5L, "Zmazaná");
        deleted.setDeletedAt(LocalDateTime.now());
        pizza.setTags(Set.of(deleted));
        when(pizzas.searchActive("", null)).thenReturn(List.of(pizza));
        when(variants.findByPizzaIdIn(List.of(1L))).thenReturn(List.of());
        PizzaOffer.Card card = service.list("", "5").pizzas().getFirst();
        assertNull(card.fromPrice());
        assertEquals(List.of(), card.tags());
        verify(pizzas, org.mockito.Mockito.atLeastOnce()).searchActive("", null);
    }

    @Test
    void cardsListIngredientsWithoutTheBaseAndClassifyThem() {
        when(pizzas.searchActive("", null)).thenReturn(List.of(pizza));
        Ingredient tomato = ingredient("Paradajkový základ", IngredientType.BASE_TOMATO);
        pizza.setIngredients(Set.of(tomato, ingredient("Olivy", IngredientType.VEGAN), ingredient("Bazalka", IngredientType.VEGAN)));
        PizzaOffer.Card card = service.list("", null).pizzas().getFirst();
        assertEquals(List.of("Bazalka", "Olivy"), card.ingredients());
        assertEquals("VEGAN", card.badge());
        pizza.setIngredients(Set.of(tomato, ingredient("Syr", IngredientType.VEGETARIAN)));
        assertEquals("VEGETARIAN", service.list("", null).pizzas().getFirst().badge());
        pizza.setIngredients(Set.of(tomato, ingredient("Šunka", IngredientType.MEAT)));
        assertNull(service.list("", null).pizzas().getFirst().badge());
        pizza.setIngredients(Set.of());
        assertNull(service.list("", null).pizzas().getFirst().badge());
    }

    @Test
    void detailClassifiesIngredientsAndOrdersSizes() {
        when(pizzas.findBySlugAndActiveTrueAndDeletedAtIsNull("margherita")).thenReturn(Optional.of(pizza));
        when(variants.findByPizzaIdIn(List.of(1L))).thenReturn(List.of(
            variant(PizzaSize.LARGE, "Veľká", "11.00"), variant(PizzaSize.SMALL, "Malá", "7.50")));
        Ingredient tomato = ingredient("Paradajkový základ", IngredientType.BASE_TOMATO);
        Ingredient cream = ingredient("Smotanový základ", IngredientType.BASE_CREAM);
        Ingredient vegan = ingredient("Bazalka", IngredientType.VEGAN);
        pizza.setIngredients(Set.of(tomato, vegan));
        PizzaOffer.Detail detail = service.detail("margherita");
        assertEquals("VEGAN", detail.badge());
        assertEquals(List.of("Paradajkový základ"), detail.bases());
        assertEquals(List.of("Malá", "Veľká"), detail.variants().stream().map(PizzaOffer.Variant::label).toList());
        pizza.setIngredients(Set.of(cream, vegan));
        assertEquals("VEGETARIAN", service.detail("margherita").badge());
        assertEquals(List.of("Smotanový základ"), service.detail("margherita").bases());
        pizza.setIngredients(Set.of(tomato, ingredient("Syr", IngredientType.VEGETARIAN)));
        assertEquals("VEGETARIAN", service.detail("margherita").badge());
        pizza.setIngredients(Set.of(cream, ingredient("Šunka", IngredientType.MEAT)));
        assertNull(service.detail("margherita").badge());
        pizza.setIngredients(Set.of());
        assertEquals("VEGAN", service.detail("margherita").badge());
    }

    @Test
    void acceptsHttpAndLocalImagesButRejectsUnsafeImagesAndMissingPizza() {
        when(pizzas.findBySlugAndActiveTrueAndDeletedAtIsNull("margherita")).thenReturn(Optional.of(pizza));
        when(variants.findByPizzaIdIn(List.of(1L))).thenReturn(List.of());
        for (String path : List.of("", "//example.com/pizza.png", "javascript:alert(1)", "JavaScript:alert(1)",
                "data:image/png;base64,AAAA", "file:///C:/pizza.png", "ftp://example.com/pizza.png", "https://user@example.com/a",
                "../pizza.png", "images/../../pizza.png", "images\\pizza.png")) {
            pizza.setImagePath(path);
            assertNull(service.detail("margherita").imagePath(), path);
        }
        pizza.setImagePath("images/my pizza.png");
        assertEquals("/images/my%20pizza.png", service.detail("margherita").imagePath());
        pizza.setImagePath("https://example.com/a b.png?size=2");
        assertEquals("https://example.com/a%20b.png?size=2", service.detail("margherita").imagePath());
        pizza.setImagePath("http://example.com/pizza.png");
        assertEquals("http://example.com/pizza.png", service.detail("margherita").imagePath());
        assertThrows(ResponseStatusException.class, () -> service.detail("missing"));
    }

    private static Tag tag(long id, String name) {
        Tag tag = new Tag();
        ReflectionTestUtils.setField(tag, "id", id);
        tag.setName(name);
        return tag;
    }

    private static Ingredient ingredient(String name, IngredientType type) {
        Ingredient ingredient = new Ingredient();
        ingredient.setName(name);
        ingredient.setType(type);
        return ingredient;
    }

    private PizzaVariant variant(PizzaSize size, String label, String price) {
        PizzaVariant variant = new PizzaVariant();
        variant.setPizza(pizza);
        variant.setSize(size);
        variant.setSizeLabel(label);
        variant.setDiameterCm((short) 25);
        variant.setPrice(new BigDecimal(price));
        return variant;
    }
}
