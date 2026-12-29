package sk.ukf.pizzeria;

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
            new CartView.Item(2L, "Pizza", "Malá", new BigDecimal("7.50"), 2, new BigDecimal("15.00"), true)),
            new BigDecimal("15.00")));
        mvc.perform(get("/cart").with(user(customer)))
            .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("15,00")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("/orders/checkout")));
        mvc.perform(post("/cart/items").with(user(customer)).with(csrf()).param("variantId", "3").param("quantity", "2"))
            .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/cart"));
        verify(cart).add(1L, 3L, 2);
    }

    @Test
    void enforcesAuthenticationRolesAndCsrf() throws Exception {
        mvc.perform(get("/cart")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/cart").with(user("cook").roles("COOK"))).andExpect(status().isForbidden());
        mvc.perform(post("/cart/items").with(user(customer)).param("variantId", "3").param("quantity", "1"))
            .andExpect(status().isForbidden());
    }
}
