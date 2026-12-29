package sk.ukf.pizzeria.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class CookTagForm {
    @NotBlank(message = "Zadajte názov označenia.")
    @Size(max = 60, message = "Názov môže mať najviac 60 znakov.")
    private String name;

    public String getName() { return name; }
    public void setName(String name) { this.name = name == null ? null : name.strip(); }
}
