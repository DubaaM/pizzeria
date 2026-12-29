package sk.ukf.pizzeria;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import sk.ukf.pizzeria.config.SecurityConfig;
import sk.ukf.pizzeria.controller.CourierController;
import sk.ukf.pizzeria.dto.OrderView;
import sk.ukf.pizzeria.entity.AppUser;
import sk.ukf.pizzeria.entity.OrderStatus;
import sk.ukf.pizzeria.entity.UserRole;
import sk.ukf.pizzeria.exception.OrderException;
import sk.ukf.pizzeria.security.AppPrincipal;
import sk.ukf.pizzeria.service.CartService;
import sk.ukf.pizzeria.service.DeliveryService;

@WebMvcTest(CourierController.class)
@Import(SecurityConfig.class)
class CourierControllerTests {
    @Autowired private MockMvc mvc;
    @MockitoBean private DeliveryService deliveries;
    @MockitoBean private CartService cart;
    private final AppPrincipal courier = courier();

    @Test
    void rendersPhoneAndMapLinksWithEscapedText() throws Exception {
        when(deliveries.mine(5L)).thenReturn(List.of(order(20L, OrderStatus.OUT_FOR_DELIVERY, "+421 911/222 333")));
        when(deliveries.ready(5L)).thenReturn(List.of(order(21L, OrderStatus.READY, "0999888777")));
        mvc.perform(get("/courier").with(user(courier))).andExpect(status().isOk())
            .andExpect(content().string(containsString("href=\"tel:+421911222333\"")))
            .andExpect(content().string(containsString("https://www.google.com/maps/search/?api=1&amp;query=Hlavn%C3%A1%201%20%26%20x,%2094901%20Nitra")))
            .andExpect(content().string(containsString("/courier/orders/20/deliver")))
            .andExpect(content().string(containsString("/courier/orders/21/take")))
            .andExpect(content().string(containsString("&lt;script&gt;alert(1)&lt;/script&gt;")))
            .andExpect(content().string(not(containsString("<script>alert(1)"))))
            // The phone number is shown only to the courier who took the order over.
            .andExpect(content().string(not(containsString("0999888777"))));
    }

    @Test
    void changesStatusOnlyByPostWithCsrf() throws Exception {
        for (String action : new String[] {"take", "deliver"}) {
            mvc.perform(get("/courier/orders/20/" + action).with(user(courier))).andExpect(status().isMethodNotAllowed());
            mvc.perform(post("/courier/orders/20/" + action).with(user(courier))).andExpect(status().isForbidden());
        }
        verifyNoInteractions(deliveries);
        for (String action : new String[] {"take", "deliver"}) {
            mvc.perform(post("/courier/orders/20/" + action).with(user(courier)).with(csrf()))
                .andExpect(redirectedUrl("/courier")).andExpect(flash().attributeExists("successMessage"));
        }
        verify(deliveries).takeOver(5L, 20L);
        verify(deliveries).deliver(5L, 20L);
    }

    @Test
    void rejectsOtherRoles() throws Exception {
        for (String role : new String[] {"CUSTOMER", "COOK"}) {
            mvc.perform(get("/courier").with(user("x").roles(role))).andExpect(status().isForbidden());
            mvc.perform(post("/courier/orders/20/take").with(user("x").roles(role)).with(csrf())).andExpect(status().isForbidden());
            mvc.perform(post("/courier/orders/20/deliver").with(user("x").roles(role)).with(csrf())).andExpect(status().isForbidden());
        }
        mvc.perform(get("/courier")).andExpect(redirectedUrl("/login"));
        verifyNoInteractions(deliveries);
    }

    @Test
    void showsErrorsAndHidesForeignOrders() throws Exception {
        doThrow(new OrderException("Už prevzatá.")).when(deliveries).takeOver(5L, 20L);
        mvc.perform(post("/courier/orders/20/take").with(user(courier)).with(csrf()))
            .andExpect(redirectedUrl("/courier")).andExpect(flash().attribute("errorMessage", "Už prevzatá."));
        doThrow(new ResponseStatusException(HttpStatus.NOT_FOUND)).when(deliveries).deliver(5L, 20L);
        mvc.perform(post("/courier/orders/20/deliver").with(user(courier)).with(csrf())).andExpect(status().isNotFound());
    }

    private static OrderView order(Long id, OrderStatus status, String phone) {
        BigDecimal total = new BigDecimal("15.00");
        return new OrderView(id, status, null, total, BigDecimal.ZERO, total, "Jana", "jana@example.sk", phone,
            "Hlavná 1 & x", "Nitra", "94901", "<script>alert(1)</script>", List.of());
    }

    private static AppPrincipal courier() {
        AppUser user = new AppUser();
        ReflectionTestUtils.setField(user, "id", 5L);
        user.setFirstName("Tomáš");
        user.setLastName("Biely");
        user.setEmail("courier@example.sk");
        user.setPasswordHash("hash");
        user.setRole(UserRole.COURIER);
        return new AppPrincipal(user);
    }
}
