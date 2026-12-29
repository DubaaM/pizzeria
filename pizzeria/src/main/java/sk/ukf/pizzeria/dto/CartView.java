package sk.ukf.pizzeria.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;

public record CartView(List<Item> items, BigDecimal total) {
    public record Item(Long id, String name, String size, BigDecimal price, int quantity,
                       BigDecimal lineTotal, boolean available, String slug, String imagePath) {}

    /**
     * What the customer sees at checkout, e.g. "5:2:7.50;" (item id : quantity : unit price). The form sends
     * it back only to be compared with the current cart, it is never used as a source of prices.
     */
    public String snapshot() {
        return items.stream().map(item -> snapshotLine(item.id(), item.quantity(), item.price()))
            .collect(Collectors.joining());
    }

    public static String snapshotLine(Long itemId, int quantity, BigDecimal price) {
        return itemId + ":" + quantity + ":" + price.toPlainString() + ";";
    }
}
