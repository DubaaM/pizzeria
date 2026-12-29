package sk.ukf.pizzeria.service;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import sk.ukf.pizzeria.dto.CartView;
import sk.ukf.pizzeria.entity.AppUser;
import sk.ukf.pizzeria.entity.Cart;
import sk.ukf.pizzeria.entity.CartItem;
import sk.ukf.pizzeria.entity.Pizza;
import sk.ukf.pizzeria.entity.PizzaVariant;
import sk.ukf.pizzeria.repository.AppUserRepository;
import sk.ukf.pizzeria.repository.CartItemRepository;
import sk.ukf.pizzeria.repository.CartRepository;
import sk.ukf.pizzeria.repository.PizzaVariantRepository;

@Service
@PreAuthorize("hasRole('CUSTOMER') and #userId == principal.id")
public class CartService {
    private static final int MAX_QUANTITY = 20;
    private final AppUserRepository users;
    private final CartRepository carts;
    private final CartItemRepository items;
    private final PizzaVariantRepository variants;

    public CartService(AppUserRepository users, CartRepository carts, CartItemRepository items,
                       PizzaVariantRepository variants) {
        this.users = users;
        this.carts = carts;
        this.items = items;
        this.variants = variants;
    }

    @Transactional(readOnly = true)
    public CartView get(Long userId) {
        List<CartView.Item> lines = items.findByCartUserIdOrderById(userId).stream().map(item -> {
            PizzaVariant variant = item.getPizzaVariant();
            Pizza pizza = variant.getPizza();
            BigDecimal total = variant.getPrice().multiply(BigDecimal.valueOf(item.getQuantity()));
            return new CartView.Item(item.getId(), pizza.getName(), variant.getSizeLabel(), variant.getPrice(),
                item.getQuantity(), total, pizza.getActive() && pizza.getDeletedAt() == null,
                pizza.getSlug(), PizzaImagePath.normalize(pizza.getImagePath()));
        }).toList();
        return new CartView(lines, lines.stream().map(CartView.Item::lineTotal).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    @Transactional(readOnly = true)
    public long count(Long userId) {
        return items.countPieces(userId);
    }

    /** Price of the pizzas before they are added. Nothing is saved. */
    @Transactional(readOnly = true)
    public BigDecimal price(Long userId, Long variantId, int quantity) {
        checkQuantity(quantity);
        return availableVariant(variantId).getPrice().multiply(BigDecimal.valueOf(quantity));
    }

    /** Returns the id of the cart line with the added pizza. */
    @Transactional
    public Long add(Long userId, Long variantId, int quantity) {
        checkQuantity(quantity);
        AppUser user = lockUser(userId);
        PizzaVariant variant = availableVariant(variantId);
        Cart cart = carts.findByUserId(userId).orElseGet(() -> {
            Cart created = new Cart();
            created.setUser(user);
            return carts.save(created);
        });
        CartItem item = items.findByCartUserIdAndPizzaVariantId(userId, variantId).orElseGet(() -> {
            CartItem created = new CartItem();
            created.setCart(cart);
            created.setPizzaVariant(variant);
            created.setQuantity(0);
            return created;
        });
        int updated = item.getQuantity() + quantity;
        if (updated > MAX_QUANTITY) {
            throw new IllegalArgumentException("V košíku môže byť najviac 20 kusov tej istej pizze v jednej veľkosti.");
        }
        item.setQuantity(updated);
        items.save(item);
        return item.getId();
    }

    @Transactional
    public void update(Long userId, Long itemId, int quantity) {
        checkQuantity(quantity);
        lockUser(userId);
        CartItem item = items.findByIdAndCartUserId(itemId, userId).orElseThrow(CartService::notFound);
        item.setQuantity(quantity);
    }

    @Transactional
    public void remove(Long userId, Long itemId) {
        lockUser(userId);
        items.delete(items.findByIdAndCartUserId(itemId, userId).orElseThrow(CartService::notFound));
    }

    private PizzaVariant availableVariant(Long variantId) {
        PizzaVariant variant = variants.findById(variantId).orElseThrow(CartService::notFound);
        if (!variant.getPizza().getActive() || variant.getPizza().getDeletedAt() != null) {
            throw new IllegalArgumentException("Táto pizza už nie je dostupná.");
        }
        return variant;
    }

    private AppUser lockUser(Long userId) {
        return users.findLockedByIdAndEnabledTrueAndDeletedAtIsNull(userId).orElseThrow(CartService::notFound);
    }

    private static void checkQuantity(int quantity) {
        if (quantity < 1 || quantity > MAX_QUANTITY) {
            throw new IllegalArgumentException("Počet kusov musí byť od 1 do 20.");
        }
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
