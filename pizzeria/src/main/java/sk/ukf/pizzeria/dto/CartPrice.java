package sk.ukf.pizzeria.dto;

import java.math.BigDecimal;

/** Price of the chosen size and quantity, shown before the pizza is added. */
public record CartPrice(String price) {
    public static CartPrice of(BigDecimal price) {
        return new CartPrice(CartUpdate.format(price));
    }
}
