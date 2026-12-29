package sk.ukf.pizzeria;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import sk.ukf.pizzeria.entity.AppUser;
import sk.ukf.pizzeria.entity.Cart;
import sk.ukf.pizzeria.entity.CartItem;
import sk.ukf.pizzeria.entity.Pizza;
import sk.ukf.pizzeria.entity.PizzaSize;
import sk.ukf.pizzeria.entity.PizzaVariant;
import sk.ukf.pizzeria.entity.UserRole;
import sk.ukf.pizzeria.security.AppPrincipal;

/** The whole way of a changed quantity, from the request to the real database. */
@SpringBootTest
@Transactional
class CartUpdateIntegrationTests {
    @Autowired private WebApplicationContext context;
    @Autowired private EntityManager entityManager;
    private final String key = UUID.randomUUID().toString();
    private MockMvc mvc;
    private AppPrincipal owner;
    private AppPrincipal other;
    private Long itemId;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        AppUser customer = customer("owner");
        owner = new AppPrincipal(customer);
        other = new AppPrincipal(customer("other"));
        Cart cart = new Cart();
        cart.setUser(customer);
        entityManager.persist(cart);
        itemId = item(cart, "a", "7.50", 2);
        item(cart, "b", "100.10", 10);
        entityManager.flush();
        entityManager.clear();
    }

    @Test
    void savesTheQuantityAndReturnsSumsOfTheServer() throws Exception {
        // A price sent by the browser is ignored.
        mvc.perform(update(3).with(user(owner)).with(csrf()).param("price", "0.01").param("lineTotal", "0.01"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.quantity").value(3))
            .andExpect(jsonPath("$.lineTotal").value("22,50"))
            .andExpect(jsonPath("$.total").value("1.023,50"))
            .andExpect(jsonPath("$.count").value(13));
        assertEquals(3, quantity());
        for (int limit : new int[] {1, 20}) {
            mvc.perform(update(limit).with(user(owner)).with(csrf())).andExpect(status().isOk());
            assertEquals(limit, quantity());
        }
    }

    @Test
    void refusesForeignItemsWrongQuantitiesAndMissingCsrf() throws Exception {
        mvc.perform(update(5).with(user(other)).with(csrf())).andExpect(status().isNotFound());
        for (int wrong : new int[] {0, 21, -1}) {
            mvc.perform(update(wrong).with(user(owner)).with(csrf())).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Počet kusov musí byť od 1 do 20."));
        }
        mvc.perform(update(5).with(user(owner))).andExpect(status().isForbidden());
        assertEquals(2, quantity());
    }

    @Test
    void plainFormWorksWithoutJavaScript() throws Exception {
        mvc.perform(post("/cart/items/" + itemId).param("quantity", "4").with(user(owner)).with(csrf()))
            .andExpect(redirectedUrl("/cart")).andExpect(flash().attributeExists("successMessage"));
        assertEquals(4, quantity());
        mvc.perform(post("/cart/items/" + itemId).param("quantity", "21").with(user(owner)).with(csrf()))
            .andExpect(redirectedUrl("/cart")).andExpect(flash().attributeExists("errorMessage"));
        mvc.perform(post("/cart/items/" + itemId).param("quantity", "5").with(user(other)).with(csrf()))
            .andExpect(status().isNotFound());
        assertEquals(4, quantity());
    }

    @Test
    void addsInPlaceAndReturnsSumsOfTheServer() throws Exception {
        // A new line, then the same line again. A price sent by the browser is ignored.
        Long variant = variant("c", "9.90").getId();
        mvc.perform(add(variant, 1).with(user(owner)).with(csrf()).param("price", "0.01"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("c" + key))
            .andExpect(jsonPath("$.size").value("Malá"))
            .andExpect(jsonPath("$.image").value("/images/c" + key + ".webp"))
            .andExpect(jsonPath("$.quantity").value(1))
            .andExpect(jsonPath("$.lineTotal").value("9,90"))
            .andExpect(jsonPath("$.total").value("1.025,90"))
            .andExpect(jsonPath("$.count").value(13));
        mvc.perform(add(variant, 2).with(user(owner)).with(csrf())).andExpect(status().isOk())
            .andExpect(jsonPath("$.quantity").value(3)).andExpect(jsonPath("$.lineTotal").value("29,70"));
        // The first pizza of a customer who has no cart yet.
        mvc.perform(add(variant, 1).with(user(other)).with(csrf())).andExpect(status().isOk())
            .andExpect(jsonPath("$.count").value(1));
    }

    @Test
    void refusesToAddOverTheLimitUnavailableOrWithoutCsrf() throws Exception {
        Long variant = entityManager.find(CartItem.class, itemId).getPizzaVariant().getId();
        String limit = "V košíku môže byť najviac 20 kusov tej istej pizze v jednej veľkosti.";
        mvc.perform(add(variant, 19).with(user(owner)).with(csrf())).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value(limit));
        mvc.perform(post("/cart/items").param("variantId", variant.toString()).param("quantity", "19")
            .with(user(owner)).with(csrf())).andExpect(redirectedUrl("/cart")).andExpect(flash().attribute("errorMessage", limit));
        for (int wrong : new int[] {0, 21}) {
            mvc.perform(add(variant, wrong).with(user(owner)).with(csrf())).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Počet kusov musí byť od 1 do 20."));
        }
        mvc.perform(add(variant, 1).with(user(owner))).andExpect(status().isForbidden());
        mvc.perform(add(Long.MAX_VALUE, 1).with(user(owner)).with(csrf())).andExpect(status().isNotFound());
        assertEquals(2, quantity());
        PizzaVariant inactive = variant("d", "5.00");
        inactive.getPizza().setActive(false);
        mvc.perform(add(inactive.getId(), 1).with(user(owner)).with(csrf())).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("Táto pizza už nie je dostupná."));
        mvc.perform(add(variant, 18).with(user(owner)).with(csrf())).andExpect(status().isOk());
        assertEquals(20, quantity());
    }

    @Test
    void calculatesThePriceBeforeAdding() throws Exception {
        Long variant = variant("e", "99.90").getId();
        mvc.perform(price(variant, 12).with(user(owner))).andExpect(status().isOk())
            .andExpect(jsonPath("$.price").value("1.198,80"));
        for (int wrong : new int[] {0, 21}) {
            mvc.perform(price(variant, wrong).with(user(owner))).andExpect(status().isBadRequest());
        }
        mvc.perform(price(Long.MAX_VALUE, 1).with(user(owner))).andExpect(status().isNotFound());
        mvc.perform(price(variant, 1)).andExpect(status().is3xxRedirection());
        mvc.perform(price(variant, 1).with(user("x").roles("COOK"))).andExpect(status().isForbidden());
        PizzaVariant inactive = variant("f", "5.00");
        inactive.getPizza().setActive(false);
        mvc.perform(price(inactive.getId(), 1).with(user(owner))).andExpect(status().isBadRequest());
        assertEquals(2, quantity());
    }

    private MockHttpServletRequestBuilder price(Long variantId, int quantity) {
        return get("/cart/price").header("X-Requested-With", "XMLHttpRequest").accept("application/json")
            .param("variantId", String.valueOf(variantId)).param("quantity", String.valueOf(quantity));
    }

    private MockHttpServletRequestBuilder add(Long variantId, int quantity) {
        return post("/cart/items").header("X-Requested-With", "XMLHttpRequest").accept("application/json")
            .param("variantId", String.valueOf(variantId)).param("quantity", String.valueOf(quantity));
    }

    private MockHttpServletRequestBuilder update(int quantity) {
        return post("/cart/items/" + itemId).header("X-Requested-With", "XMLHttpRequest")
            .accept("application/json").param("quantity", String.valueOf(quantity));
    }

    private int quantity() {
        entityManager.flush();
        entityManager.clear();
        return entityManager.find(CartItem.class, itemId).getQuantity();
    }

    private AppUser customer(String name) {
        AppUser user = new AppUser();
        user.setFirstName("Test");
        user.setLastName(name);
        user.setEmail(name + "-" + key + "@example.sk");
        user.setPasswordHash("hash");
        user.setRole(UserRole.CUSTOMER);
        entityManager.persist(user);
        return user;
    }

    private PizzaVariant variant(String name, String price) {
        Pizza pizza = new Pizza();
        pizza.setName(name + key);
        pizza.setSlug(name + key);
        entityManager.persist(pizza);
        PizzaVariant variant = new PizzaVariant();
        variant.setPizza(pizza);
        variant.setSize(PizzaSize.SMALL);
        variant.setSizeLabel("Malá");
        variant.setDiameterCm((short) 25);
        variant.setPrice(new BigDecimal(price));
        entityManager.persist(variant);
        return variant;
    }

    private Long item(Cart cart, String name, String price, int quantity) {
        CartItem item = new CartItem();
        item.setCart(cart);
        item.setPizzaVariant(variant(name, price));
        item.setQuantity(quantity);
        entityManager.persist(item);
        return item.getId();
    }
}
