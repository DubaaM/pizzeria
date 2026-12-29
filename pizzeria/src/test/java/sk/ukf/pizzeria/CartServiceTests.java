package sk.ukf.pizzeria;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import sk.ukf.pizzeria.entity.AppUser;
import sk.ukf.pizzeria.entity.Cart;
import sk.ukf.pizzeria.entity.CartItem;
import sk.ukf.pizzeria.entity.Pizza;
import sk.ukf.pizzeria.entity.PizzaVariant;
import sk.ukf.pizzeria.repository.AppUserRepository;
import sk.ukf.pizzeria.repository.CartItemRepository;
import sk.ukf.pizzeria.repository.CartRepository;
import sk.ukf.pizzeria.repository.PizzaVariantRepository;
import sk.ukf.pizzeria.service.CartService;

class CartServiceTests {
    private final AppUserRepository users = Mockito.mock(AppUserRepository.class);
    private final CartRepository carts = Mockito.mock(CartRepository.class);
    private final CartItemRepository items = Mockito.mock(CartItemRepository.class);
    private final PizzaVariantRepository variants = Mockito.mock(PizzaVariantRepository.class);
    private final CartService service = new CartService(users, carts, items, variants);
    private final AppUser user = new AppUser();
    private final Pizza pizza = new Pizza();
    private final PizzaVariant variant = new PizzaVariant();
    private final Cart cart = new Cart();
    private final CartItem item = new CartItem();

    @BeforeEach
    void setUp() {
        pizza.setName("Margherita");
        variant.setPizza(pizza);
        variant.setPrice(new BigDecimal("7.50"));
        variant.setSizeLabel("Malá");
        cart.setUser(user);
        item.setCart(cart);
        item.setPizzaVariant(variant);
        item.setQuantity(2);
        ReflectionTestUtils.setField(item, "id", 42L);
        when(users.findLockedByIdAndEnabledTrueAndDeletedAtIsNull(1L)).thenReturn(Optional.of(user));
        when(carts.findByUserId(1L)).thenReturn(Optional.of(cart));
        when(variants.findById(3L)).thenReturn(Optional.of(variant));
    }

    @Test
    void addsToExistingLineAndRejectsExcessQuantity() {
        when(items.findByCartUserIdAndPizzaVariantId(1L, 3L)).thenReturn(Optional.of(item));
        assertEquals(42L, service.add(1L, 3L, 3));
        assertEquals(5, item.getQuantity());
        assertThrows(IllegalArgumentException.class, () -> service.add(1L, 3L, 16));
        assertEquals(5, item.getQuantity());
        verify(items).save(item);
    }

    @Test
    void refusesUnavailablePizzaAndInvalidQuantities() {
        pizza.setActive(false);
        assertThrows(IllegalArgumentException.class, () -> service.add(1L, 3L, 1));
        assertThrows(IllegalArgumentException.class, () -> service.add(1L, 3L, 0));
        assertThrows(IllegalArgumentException.class, () -> service.update(1L, 42L, 21));
        verify(items, never()).save(any());
    }

    @Test
    void onlyUpdatesOrRemovesItemsBelongingToCustomer() {
        assertThrows(ResponseStatusException.class, () -> service.update(1L, 42L, 1));
        assertThrows(ResponseStatusException.class, () -> service.remove(1L, 42L));
        verify(items, never()).delete(any());
        when(items.findByIdAndCartUserId(42L, 1L)).thenReturn(Optional.of(item));
        service.update(1L, 42L, 4);
        assertEquals(4, item.getQuantity());
        service.remove(1L, 42L);
        verify(items).delete(item);
    }

    @Test
    void calculatesTotalsFromCurrentServerPrices() {
        when(items.findByCartUserIdOrderById(1L)).thenReturn(List.of(item));
        var result = service.get(1L);
        assertEquals(new BigDecimal("15.00"), result.total());
        assertEquals(new BigDecimal("15.00"), result.items().get(0).lineTotal());
    }
}
