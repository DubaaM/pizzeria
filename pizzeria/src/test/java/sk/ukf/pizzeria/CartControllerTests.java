package sk.ukf.pizzeria;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import sk.ukf.pizzeria.config.SecurityConfig;
import sk.ukf.pizzeria.controller.CartController;
import sk.ukf.pizzeria.dto.CartView;
import sk.ukf.pizzeria.entity.AppUser;
import sk.ukf.pizzeria.entity.UserRole;
import sk.ukf.pizzeria.security.AppPrincipal;
import sk.ukf.pizzeria.service.CartService;

@WebMvcTest(CartController.class)
@Import(SecurityConfig.class)
class CartControllerTests {
    @Autowired private MockMvc mvc;
    @MockitoBean private CartService cart;
    private AppPrincipal customer;

    @BeforeEach
    void setUp() {
        AppUser user = new AppUser();
        ReflectionTestUtils.setField(user, "id", 1L);
        user.setFirstName("Jana");
        user.setLastName("Nováková");
        user.setEmail("jana@example.sk");
        user.setPasswordHash("hash");
        user.setRole(UserRole.CUSTOMER);
        customer = new AppPrincipal(user);
    }

    @Test
    void rendersAndChangesCustomerCart() throws Exception {
        when(cart.get(1L)).thenReturn(new CartView(List.of(
            new CartView.Item(2L, "Pizza", "Malá", new BigDecimal("7.50"), 2, new BigDecimal("15.00"), true, "sampinonova", null)),
            new BigDecimal("15.00")));
        mvc.perform(get("/cart").with(user(customer)))
            .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("15,00")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("/orders/checkout")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("/images/sampinonova.webp")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("aria-label=\"Znížiť počet: Pizza, Malá\"")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("aria-label=\"Zvýšiť počet: Pizza, Malá\"")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("aria-label=\"Odstrániť z košíka: Pizza, Malá\"")))
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Upraviť"))));
        mvc.perform(post("/cart/items").with(user(customer)).with(csrf()).param("variantId", "3").param("quantity", "2"))
            .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/cart"));
        verify(cart).add(1L, 3L, 2);
    }

    @Test
    void disablesButtonsAtTheLimits() throws Exception {
        for (int quantity : new int[] {1, 2, 20}) {
            when(cart.get(1L)).thenReturn(new CartView(List.of(new CartView.Item(2L, "Pizza", "Malá",
                new BigDecimal("7.50"), quantity, new BigDecimal("7.50"), true, "pizza", null)), new BigDecimal("7.50")));
            String page = mvc.perform(get("/cart").with(user(customer))).andReturn().getResponse().getContentAsString();
            String minus = page.substring(page.indexOf("data-step=\"-1\""));
            String plus = page.substring(page.indexOf("data-step=\"1\""));
            assertEquals(quantity == 1, minus.substring(0, minus.indexOf('>')).contains("disabled"));
            assertEquals(quantity == 20, plus.substring(0, plus.indexOf('>')).contains("disabled"));
            assertTrue(plus.contains("value=\"" + (quantity + 1) + "\""));
        }
    }

    @Test
    void quantityChangeNeedsCustomerAndCsrf() throws Exception {
        for (String role : new String[] {"COOK", "COURIER"}) {
            mvc.perform(post("/cart/items/2").header("X-Requested-With", "XMLHttpRequest").param("quantity", "3")
                .with(user("x").roles(role)).with(csrf())).andExpect(status().isForbidden());
        }
        // This is what an expired session looks like: no user and no valid token.
        mvc.perform(post("/cart/items/2").header("X-Requested-With", "XMLHttpRequest").param("quantity", "3"))
            .andExpect(status().isForbidden());
        verify(cart, never()).update(any(), any(), anyInt());
    }

    @Test
    void addingInPlaceNeedsCustomerAndCsrf() throws Exception {
        for (String role : new String[] {"COOK", "COURIER"}) {
            mvc.perform(post("/cart/items").header("X-Requested-With", "XMLHttpRequest").param("variantId", "3")
                .param("quantity", "1").with(user("x").roles(role)).with(csrf())).andExpect(status().isForbidden());
        }
        mvc.perform(post("/cart/items").header("X-Requested-With", "XMLHttpRequest").param("variantId", "3")
            .param("quantity", "1").with(csrf())).andExpect(status().is3xxRedirection());
        mvc.perform(post("/cart/items").header("X-Requested-With", "XMLHttpRequest").param("variantId", "3")
            .param("quantity", "1")).andExpect(status().isForbidden());
        verify(cart, never()).add(any(), any(), anyInt());
    }

    @Test
    void enforcesAuthenticationRolesAndCsrf() throws Exception {
        mvc.perform(get("/cart")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/cart").with(user("cook").roles("COOK"))).andExpect(status().isForbidden());
        mvc.perform(post("/cart/items").with(user(customer)).param("variantId", "3").param("quantity", "1"))
            .andExpect(status().isForbidden());
    }
}
