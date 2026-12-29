package sk.ukf.pizzeria.dto;

import java.time.format.DateTimeFormatter;
import java.util.List;
import sk.ukf.pizzeria.entity.CustomerOrder;
import sk.ukf.pizzeria.entity.OrderItem;

/** What the kitchen needs to prepare an order. Contact data of the customer is left out on purpose. */
public record CookOrderView(Long id, String createdAt, String note, List<Item> items) {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    public record Item(String name, String size, int quantity) {}

    /** New orders that any cook can take over, and orders that this cook is preparing. */
    public record Board(List<CookOrderView> available, List<CookOrderView> mine) {}

    public static CookOrderView of(CustomerOrder order, List<OrderItem> items) {
        return new CookOrderView(order.getId(), order.getCreatedAt().format(TIME), order.getNote(), items.stream()
            .map(item -> new Item(item.getPizzaName(), item.getSizeLabel(), item.getQuantity())).toList());
    }
}
