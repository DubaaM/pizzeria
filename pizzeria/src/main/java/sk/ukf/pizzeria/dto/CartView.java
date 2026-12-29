package sk.ukf.pizzeria.dto;

import java.math.BigDecimal;
import java.util.List;

public record CartView(List<Item> items, BigDecimal total) {
    public record Item(Long id, String name, String size, BigDecimal price, int quantity,
                       BigDecimal lineTotal, boolean available) {}
}
