package sk.ukf.pizzeria.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

public class CookPizzaForm {
    @NotBlank(message = "Zadajte názov pizze.")
    @Size(max = 120, message = "Názov môže mať najviac 120 znakov.")
    private String name;
    @Size(max = 16383, message = "Popis je príliš dlhý.")
    private String description;
    @Size(max = 255, message = "Adresa obrázka môže mať najviac 255 znakov.")
    private String imagePath;
    @NotNull(message = "Zadajte cenu malej pizze.")
    @DecimalMin(value = "0", inclusive = false, message = "Cena malej pizze musí byť kladná.")
    @DecimalMax(value = "999999.994", message = "Cena malej pizze je príliš vysoká.")
    @Digits(integer = 6, fraction = 10, message = "Zadajte platnú cenu malej pizze.")
    private BigDecimal smallPrice;
    @NotNull(message = "Zadajte cenu strednej pizze.")
    @DecimalMin(value = "0", inclusive = false, message = "Cena strednej pizze musí byť kladná.")
    @DecimalMax(value = "999999.994", message = "Cena strednej pizze je príliš vysoká.")
    @Digits(integer = 6, fraction = 10, message = "Zadajte platnú cenu strednej pizze.")
    private BigDecimal mediumPrice;
    @NotNull(message = "Zadajte cenu veľkej pizze.")
    @DecimalMin(value = "0", inclusive = false, message = "Cena veľkej pizze musí byť kladná.")
    @DecimalMax(value = "999999.994", message = "Cena veľkej pizze je príliš vysoká.")
    @Digits(integer = 6, fraction = 10, message = "Zadajte platnú cenu veľkej pizze.")
    private BigDecimal largePrice;
    private List<Long> ingredientIds = new ArrayList<>();
    private List<Long> tagIds = new ArrayList<>();

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getImagePath() { return imagePath; }
    public void setImagePath(String imagePath) { this.imagePath = imagePath; }
    public BigDecimal getSmallPrice() { return smallPrice; }
    public void setSmallPrice(BigDecimal price) { this.smallPrice = price; }
    public BigDecimal getMediumPrice() { return mediumPrice; }
    public void setMediumPrice(BigDecimal price) { this.mediumPrice = price; }
    public BigDecimal getLargePrice() { return largePrice; }
    public void setLargePrice(BigDecimal price) { this.largePrice = price; }
    public List<Long> getIngredientIds() { return ingredientIds; }
    public void setIngredientIds(List<Long> ids) { this.ingredientIds = ids; }
    public List<Long> getTagIds() { return tagIds; }
    public void setTagIds(List<Long> ids) { this.tagIds = ids; }
}
