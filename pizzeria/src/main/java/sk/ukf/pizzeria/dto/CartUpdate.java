package sk.ukf.pizzeria.dto;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** Answer to a changed quantity. All sums are calculated and formatted here, the browser only shows them. */
public record CartUpdate(int quantity, String lineTotal, String total, int count) {
    public static CartUpdate of(CartView.Item item, CartView cart) {
        return new CartUpdate(item.quantity(), format(item.lineTotal()), format(cart.total()),
            cart.items().stream().mapToInt(CartView.Item::quantity).sum());
    }

    /** The same form as in the templates, e.g. 1.234,50. */
    static String format(BigDecimal amount) {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.ROOT);
        symbols.setGroupingSeparator('.');
        symbols.setDecimalSeparator(',');
        return new DecimalFormat("#,##0.00", symbols).format(amount);
    }
}
