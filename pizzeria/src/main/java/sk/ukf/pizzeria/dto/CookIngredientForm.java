package sk.ukf.pizzeria.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import sk.ukf.pizzeria.entity.IngredientType;

public class CookIngredientForm {
    @NotBlank(message = "Zadajte názov ingrediencie.")
    @Size(max = 100, message = "Názov môže mať najviac 100 znakov.")
    private String name;
    @NotNull(message = "Vyberte typ ingrediencie.")
    private IngredientType type;

    public String getName() { return name; }
    public void setName(String name) { this.name = name == null ? null : name.strip(); }
    public IngredientType getType() { return type; }
    public void setType(IngredientType type) { this.type = type; }
}
