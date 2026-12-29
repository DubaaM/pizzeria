package sk.ukf.pizzeria.dto;

/** Answer to an added pizza, for the mini cart. The quantity and line total are those of the whole cart line. */
public record CartAdded(String name, String size, String image, int quantity, String lineTotal, String total,
                        int count) {
    public static CartAdded of(CartView.Item item, CartView cart) {
        CartUpdate sums = CartUpdate.of(item, cart);
        // The same picture as in pizza-fragments.html.
        String image = item.imagePath() != null ? item.imagePath() : "/images/" + item.slug() + ".webp";
        return new CartAdded(item.name(), item.size(), image, sums.quantity(), sums.lineTotal(), sums.total(),
            sums.count());
    }
}
