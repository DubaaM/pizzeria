package sk.ukf.pizzeria;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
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
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import sk.ukf.pizzeria.config.SecurityConfig;
import sk.ukf.pizzeria.controller.CookPizzaController;
import sk.ukf.pizzeria.dto.CookPizzaForm;
import sk.ukf.pizzeria.dto.CookPizzaView;
import sk.ukf.pizzeria.service.CartService;
import sk.ukf.pizzeria.service.CookPizzaService;

@WebMvcTest(CookPizzaController.class)
@Import(SecurityConfig.class)
class CookPizzaControllerTests {
    @Autowired private MockMvc mvc;
    @MockitoBean private CookPizzaService pizzas;
    @MockitoBean private CartService cart;

    @BeforeEach
    void setup() {
        when(pizzas.options()).thenReturn(new CookPizzaView.Options(
            List.of(new CookPizzaView.Option(1L, "Paradajkový základ")), List.of()));
        when(pizzas.list()).thenReturn(List.of(new CookPizzaView(1L, "<Pizza>", false)));
    }

    @Test
    void restrictsRoutesAndRequiresCsrf() throws Exception {
        mvc.perform(get("/cook/pizzas").with(user("customer").roles("CUSTOMER"))).andExpect(status().isForbidden());
        mvc.perform(post("/cook/pizzas/new").with(user("customer").roles("CUSTOMER")).with(csrf()))
            .andExpect(status().isForbidden());
        mvc.perform(post("/cook/pizzas/1/retire").with(user("cook").roles("COOK")))
            .andExpect(status().isForbidden());
        mvc.perform(post("/cook/pizzas/1/retire").with(user("cook").roles("COOK")).with(csrf()))
            .andExpect(status().is3xxRedirection());
        verify(pizzas).retire(1L);
    }

    @Test
    void rendersListAndPreservesInvalidInputs() throws Exception {
        mvc.perform(get("/cook/pizzas").with(user("cook").roles("COOK")))
            .andExpect(status().isOk()).andExpect(content().string(containsString("&lt;Pizza&gt;")))
            .andExpect(content().string(containsString("Vrátiť do ponuky")));
        mvc.perform(get("/cook/pizzas/new").with(user("cook").roles("COOK")))
            .andExpect(status().isOk()).andExpect(content().string(containsString("_csrf")));
        doThrow(new CookPizzaService.FormError("ingredientIds", "Vyberte práve jeden základ pizze."))
            .when(pizzas).create(any());
        mvc.perform(post("/cook/pizzas/new").with(user("cook").roles("COOK")).with(csrf())
                .param("name", "Moja pizza").param("smallPrice", "5").param("mediumPrice", "7")
                .param("largePrice", "9").param("ingredientIds", "1"))
            .andExpect(status().isOk()).andExpect(content().string(containsString("Moja pizza")))
            .andExpect(content().string(containsString("Vyberte práve jeden základ pizze.")))
            .andExpect(content().string(containsString("checked=\"checked\"")));
    }

    @Test
    void showsLocalizedErrorForInvalidPriceAndKeepsName() throws Exception {
        mvc.perform(post("/cook/pizzas/new").with(user("cook").roles("COOK")).with(csrf())
                .param("name", "Moja pizza").param("smallPrice", "not-a-number")
                .param("mediumPrice", "7").param("largePrice", "9"))
            .andExpect(status().isOk()).andExpect(content().string(containsString("Moja pizza")))
            .andExpect(content().string(containsString("value=\"not-a-number\"")))
            .andExpect(content().string(containsString("Cena malej pizze musí byť číslo.")));
    }

    @Test
    void namesTheInvalidFieldNextToIt() throws Exception {
        mvc.perform(post("/cook/pizzas/new").with(user("cook").roles("COOK")).with(csrf())
                .param("name", "Moja pizza").param("smallPrice", "5").param("mediumPrice", "-1")
                .param("largePrice", "-2"))
            .andExpect(status().isOk())
            .andExpect(content().string(not(containsString("id=\"smallPrice-error\""))))
            .andExpect(content().string(containsString("id=\"mediumPrice-error\"")))
            .andExpect(content().string(containsString("aria-describedby=\"mediumPrice-error\"")))
            .andExpect(content().string(containsString("Cena strednej pizze musí byť kladná.")))
            .andExpect(content().string(containsString("value=\"-1\"")))
            .andExpect(content().string(containsString("Cena veľkej pizze musí byť kladná.")));
        verify(pizzas, never()).create(any());
    }

    @Test
    void acceptsDecimalCommaAndPoint() throws Exception {
        mvc.perform(post("/cook/pizzas/new").with(user("cook").roles("COOK")).with(csrf())
                .param("name", "Moja pizza").param("smallPrice", "7,50").param("mediumPrice", "8.50")
                .param("largePrice", "10"))
            .andExpect(status().is3xxRedirection());
        ArgumentCaptor<CookPizzaForm> form = ArgumentCaptor.forClass(CookPizzaForm.class);
        verify(pizzas).create(form.capture());
        assertEquals(new BigDecimal("7.50"), form.getValue().getSmallPrice());
        assertEquals(new BigDecimal("8.50"), form.getValue().getMediumPrice());
    }

    @Test
    void invalidEditOfMissingPizzaReturnsNotFound() throws Exception {
        doThrow(new ResponseStatusException(HttpStatus.NOT_FOUND)).when(pizzas).requireExisting(99L);
        mvc.perform(post("/cook/pizzas/99/edit").with(user("cook").roles("COOK")).with(csrf()).param("name", ""))
            .andExpect(status().isNotFound());
    }

    @Test
    void rejectsCourierAndRedirectsAnonymousToLogin() throws Exception {
        mvc.perform(get("/cook/pizzas").with(user("courier").roles("COURIER"))).andExpect(status().isForbidden());
        mvc.perform(post("/cook/pizzas/1/delete").with(user("courier").roles("COURIER")).with(csrf()))
            .andExpect(status().isForbidden());
        mvc.perform(get("/cook/pizzas")).andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/login"));
        mvc.perform(post("/cook/pizzas/1/delete").with(csrf())).andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/login"));
        verify(pizzas, never()).delete(any());
    }

    @Test
    void stateChangesRejectGet() throws Exception {
        for (String action : List.of("retire", "restore", "delete")) {
            mvc.perform(get("/cook/pizzas/1/" + action).with(user("cook").roles("COOK")))
                .andExpect(status().isMethodNotAllowed());
        }
        verify(pizzas, never()).retire(any());
        verify(pizzas, never()).restore(any());
        verify(pizzas, never()).delete(any());
    }
}
