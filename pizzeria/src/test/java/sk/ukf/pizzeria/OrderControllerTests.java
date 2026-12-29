package sk.ukf.pizzeria;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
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
import sk.ukf.pizzeria.controller.OrderController;
import sk.ukf.pizzeria.dto.CartView;
import sk.ukf.pizzeria.dto.DiscountOption;
import sk.ukf.pizzeria.dto.OrderView;
import sk.ukf.pizzeria.entity.AppUser;
import sk.ukf.pizzeria.entity.OrderStatus;
import sk.ukf.pizzeria.entity.UserRole;
import sk.ukf.pizzeria.exception.OrderException;
import sk.ukf.pizzeria.security.AppPrincipal;
import sk.ukf.pizzeria.service.CartService;
import sk.ukf.pizzeria.service.DiscountService;
import sk.ukf.pizzeria.service.OrderService;

@WebMvcTest(OrderController.class)
@Import(SecurityConfig.class)
class OrderControllerTests {
    @Autowired private MockMvc mvc;
    @MockitoBean private CartService cart;
    @MockitoBean private OrderService orders;
    @MockitoBean private DiscountService discounts;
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
        when(cart.get(1L)).thenReturn(new CartView(List.of(
            new CartView.Item(2L, "Pizza", "Malá", new BigDecimal("7.50"), 2, new BigDecimal("15.00"), true, "sampinonova", null)),
            new BigDecimal("15.00")));
    }

    @Test
    void rendersCheckoutAndPlacesValidOrder() throws Exception {
        mvc.perform(get("/orders/checkout").with(user(customer)))
            .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("15,00")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("name=\"checkoutToken\"")));
        when(orders.place(eq(1L), any())).thenReturn(10L);
        mvc.perform(post("/orders/checkout").with(user(customer)).with(csrf())
                .param("name", "Jana").param("email", "jana@example.sk").param("phone", "123")
                .param("street", "Hlavná 1").param("city", "Nitra").param("postalCode", "94901")
                .param("confirmedCart", "2:2:7.50;")
                .param("checkoutToken", "653c4be7-03f2-4c64-98ba-954f258e63b9"))
            .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/orders/10"));
    }

    @Test
    void rejectsInvalidInputAndEnforcesSecurity() throws Exception {
        mvc.perform(post("/orders/checkout").with(user(customer)).with(csrf())
                .param("name", " ").param("checkoutToken", "invalid"))
            .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("Skontrolujte")));
        verify(orders, never()).place(any(), any());
        mvc.perform(get("/orders/checkout").with(user("cook").roles("COOK"))).andExpect(status().isForbidden());
        mvc.perform(post("/orders/checkout").with(user(customer))).andExpect(status().isForbidden());
    }

    @Test
    void rendersOrderHistoryAndDetails() throws Exception {
        OrderView order = new OrderView(10L, OrderStatus.NEW, null, new BigDecimal("15.00"),
            new BigDecimal("1.50"), new BigDecimal("13.50"),
            "Jana", "jana@example.sk", "123", "Hlavná 1", "Nitra", "94901", null,
            List.of(new OrderView.Item("Pizza", "Malá", new BigDecimal("7.50"), 2, new BigDecimal("15.00"))));
        when(orders.list(1L)).thenReturn(List.of(order));
        when(orders.get(1L, 10L)).thenReturn(order);
        mvc.perform(get("/orders").with(user(customer)))
            .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("Nová")));
        mvc.perform(get("/orders/10").with(user(customer)))
            .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("Pizza")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("15,00")))
            .andExpect(content().string(containsString("1,50"))).andExpect(content().string(containsString("13,50")))
            .andExpect(content().string(containsString("7,50")))
            .andExpect(content().string(containsString("action=\"/orders/10/cancel\"")));
    }

    @Test
    void offersOwnCodesWithServerCalculatedTotal() throws Exception {
        when(discounts.options(1L, new BigDecimal("15.00"))).thenReturn(List.of(
            new DiscountOption("VITAJ10", 10, new BigDecimal("1.50"), new BigDecimal("13.50"))));
        mvc.perform(get("/orders/checkout").with(user(customer)))
            .andExpect(status().isOk()).andExpect(content().string(containsString("value=\"VITAJ10\"")))
            .andExpect(content().string(containsString("13,50")));
    }

    @Test
    void announcesPriceChangeTogetherWithFieldErrorsInSlovak() throws Exception {
        String changed = "Košík alebo ceny sa zmenili.";
        mvc.perform(post("/orders/checkout").with(user(customer)).with(csrf()).locale(java.util.Locale.ENGLISH)
                .param("confirmedCart", "2:2:7.00;"))
            .andExpect(content().string(containsString(changed)))
            .andExpect(content().string(containsString("Zadajte telefón.")))
            .andExpect(content().string(containsString("value=\"2:2:7.50;\"")));
        mvc.perform(post("/orders/checkout").with(user(customer)).with(csrf()).param("confirmedCart", "2:2:7.50;"))
            .andExpect(content().string(not(containsString(changed))));
    }

    @Test
    void cancelsOrderAndShowsReasonWhenItIsTooLate() throws Exception {
        mvc.perform(post("/orders/10/cancel").with(user(customer)).with(csrf()))
            .andExpect(redirectedUrl("/orders/10")).andExpect(flash().attribute("successMessage", "Objednávka bola zrušená."));
        verify(orders).cancel(1L, 10L);
        doThrow(new OrderException("Objednávku už nie je možné zrušiť.")).when(orders).cancel(1L, 11L);
        mvc.perform(post("/orders/11/cancel").with(user(customer)).with(csrf()))
            .andExpect(flash().attribute("errorMessage", "Objednávku už nie je možné zrušiť."));
        mvc.perform(post("/orders/10/cancel").with(user(customer))).andExpect(status().isForbidden());
        mvc.perform(post("/orders/10/cancel").with(user("x").roles("COURIER")).with(csrf())).andExpect(status().isForbidden());
    }
}
