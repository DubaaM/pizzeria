package sk.ukf.pizzeria.dto;

import sk.ukf.pizzeria.entity.IngredientType;

public record CookIngredientView(Long id, String name, IngredientType type) {}
