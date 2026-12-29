package sk.ukf.pizzeria;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import sk.ukf.pizzeria.controller.CookOrderController;
import sk.ukf.pizzeria.dto.CookOrderView;
import sk.ukf.pizzeria.entity.AppUser;
import sk.ukf.pizzeria.entity.UserRole;
import sk.ukf.pizzeria.exception.OrderException;
import sk.ukf.pizzeria.security.AppPrincipal;
import sk.ukf.pizzeria.service.CartService;
import sk.ukf.pizzeria.service.CookOrderService;

@WebMvcTest(CookOrderController.class)
@Import(SecurityConfig.class)
class CookOrderControllerTests {
    @Autowired private MockMvc mvc;
    @MockitoBean private CookOrderService orders;
    @MockitoBean private CartService cart;
    private final AppPrincipal cook = cook();

    @Test
    void rendersEscapedOrdersAndEmptyTemplates() throws Exception {
        when(orders.board(3L)).thenReturn(board());
        mvc.perform(get("/cook/orders").with(user(cook))).andExpect(status().isOk())
            .andExpect(content().string(containsString("/cook/orders/10/take")))
            .andExpect(content().string(containsString("/cook/orders/11/ready")))
            .andExpect(content().string(containsString("/cook/orders/0/take")))
            .andExpect(content().string(containsString("/cook/orders/0/ready")))
            .andExpect(content().string(containsString("name=\"_csrf\"")))
            .andExpect(content().string(containsString("Margherita · Malá")))
            .andExpect(content().string(containsString("&lt;script&gt;alert(1)&lt;/script&gt;")))
            .andExpect(content().string(not(containsString("<script>alert(1)"))));
        mvc.perform(get("/cook/orders/data").with(user(cook))).andExpect(status().isOk())
            .andExpect(jsonPath("$.available[0].id").value(10))
            .andExpect(jsonPath("$.available[0].items[0].quantity").value(2))
            .andExpect(jsonPath("$.mine[0].id").value(11));
    }

    @Test
    void changesStatusOnlyByPostWithCsrf() throws Exception {
        for (String action : new String[] {"take", "ready"}) {
            mvc.perform(get("/cook/orders/10/" + action).with(user(cook))).andExpect(status().isMethodNotAllowed());
            mvc.perform(post("/cook/orders/10/" + action).with(user(cook))).andExpect(status().isForbidden());
        }
        verifyNoInteractions(orders);
        for (String action : new String[] {"take", "ready"}) {
            mvc.perform(post("/cook/orders/10/" + action).with(user(cook)).with(csrf()))
                .andExpect(redirectedUrl("/cook/orders")).andExpect(flash().attributeExists("successMessage"));
        }
        verify(orders).takeOver(3L, 10L);
        verify(orders).markReady(3L, 10L);
    }

    @Test
    void rejectsOtherRoles() throws Exception {
        for (String role : new String[] {"CUSTOMER", "COURIER"}) {
            mvc.perform(get("/cook/orders").with(user("x").roles(role))).andExpect(status().isForbidden());
            mvc.perform(get("/cook/orders/data").with(user("x").roles(role))).andExpect(status().isForbidden());
            mvc.perform(post("/cook/orders/10/take").with(user("x").roles(role)).with(csrf())).andExpect(status().isForbidden());
            mvc.perform(post("/cook/orders/10/ready").with(user("x").roles(role)).with(csrf())).andExpect(status().isForbidden());
        }
        verifyNoInteractions(orders);
    }

    @Test
    void expiredSessionGoesToLoginAndPollingIsNotRememberedAsTheTarget() throws Exception {
        var session = mvc.perform(get("/cook/orders/data").accept("application/json")
                .header("X-Requested-With", "XMLHttpRequest"))
            .andExpect(redirectedUrl("/login")).andReturn().getRequest().getSession();
        assertNull(session.getAttribute("SPRING_SECURITY_SAVED_REQUEST"));
        mvc.perform(get("/cook/orders").accept("text/html")).andExpect(redirectedUrl("/login"));
    }

    @Test
    void showsErrorsAndHidesForeignOrders() throws Exception {
        doThrow(new OrderException("Už prevzatá.")).when(orders).takeOver(3L, 10L);
        mvc.perform(post("/cook/orders/10/take").with(user(cook)).with(csrf()))
            .andExpect(redirectedUrl("/cook/orders")).andExpect(flash().attribute("errorMessage", "Už prevzatá."));
        doThrow(new ResponseStatusException(HttpStatus.NOT_FOUND)).when(orders).markReady(3L, 10L);
        mvc.perform(post("/cook/orders/10/ready").with(user(cook)).with(csrf())).andExpect(status().isNotFound());
    }

    private static CookOrderView.Board board() {
        var items = List.of(new CookOrderView.Item("Margherita", "Malá", 2));
        return new CookOrderView.Board(
            List.of(new CookOrderView(10L, "15.01.2026 12:00", "<script>alert(1)</script>", items)),
            List.of(new CookOrderView(11L, "15.01.2026 12:05", null, items)));
    }

    private static AppPrincipal cook() {
        AppUser user = new AppUser();
        ReflectionTestUtils.setField(user, "id", 3L);
        user.setFirstName("Martin");
        user.setLastName("Horváth");
        user.setEmail("cook@example.sk");
        user.setPasswordHash("hash");
        user.setRole(UserRole.COOK);
        return new AppPrincipal(user);
    }
}
