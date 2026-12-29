package sk.ukf.pizzeria.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import sk.ukf.pizzeria.entity.OrderStatus;

public record OrderView(Long id, OrderStatus status, LocalDateTime createdAt, BigDecimal total,
                        String name, String email, String phone, String street, String city,
                        String postalCode, String note, List<Item> items) {
    public record Item(String name, String size, BigDecimal price, int quantity, BigDecimal total) {}
}
