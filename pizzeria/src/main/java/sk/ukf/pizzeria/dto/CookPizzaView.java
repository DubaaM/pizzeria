package sk.ukf.pizzeria.dto;

import java.util.List;

public record CookPizzaView(Long id, String name, boolean active) {
    public record Option(Long id, String name) {}
    public record Options(List<Option> ingredients, List<Option> tags) {}
}
