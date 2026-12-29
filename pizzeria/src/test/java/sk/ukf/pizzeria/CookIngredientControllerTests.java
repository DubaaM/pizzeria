package sk.ukf.pizzeria;

import static org.hamcrest.Matchers.containsString;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import sk.ukf.pizzeria.config.SecurityConfig;
import sk.ukf.pizzeria.controller.CookIngredientController;
import sk.ukf.pizzeria.dto.CookIngredientView;
import sk.ukf.pizzeria.entity.IngredientType;
import sk.ukf.pizzeria.service.CartService;
import sk.ukf.pizzeria.service.CookIngredientService;
import sk.ukf.pizzeria.service.CookPizzaService;

@WebMvcTest(CookIngredientController.class)
@Import(SecurityConfig.class)
class CookIngredientControllerTests {
    @Autowired private MockMvc mvc;
    @MockitoBean private CookIngredientService service;
    @MockitoBean private CartService cart;

    @Test
    void onlyCookWithCsrfMayChangeData() throws Exception {
        for (String role : List.of("CUSTOMER", "COURIER")) {
            mvc.perform(get("/cook/ingredients").with(user("other").roles(role))).andExpect(status().isForbidden());
            for (String path : List.of("/new", "/1/edit", "/1/delete")) {
                mvc.perform(post("/cook/ingredients" + path).with(user("other").roles(role)).with(csrf()).param("name", "Test").param("type", "VEGAN"))
                    .andExpect(status().isForbidden());
            }
        }
        mvc.perform(get("/cook/ingredients")).andExpect(redirectedUrl("/login"));
        for (String path : List.of("/new", "/1/edit", "/1/delete")) {
            mvc.perform(post("/cook/ingredients" + path).with(user("cook").roles("COOK")).param("name", "Test").param("type", "VEGAN"))
                .andExpect(status().isForbidden());
        }
        mvc.perform(get("/cook/ingredients/1/delete").with(user("cook").roles("COOK")))
            .andExpect(status().isMethodNotAllowed());
        verify(service, never()).create(any());
        verify(service, never()).update(any(), any());
        verify(service, never()).delete(any());
    }

    @Test
    void rendersEscapedListAndForm() throws Exception {
        when(service.list()).thenReturn(List.of(new CookIngredientView(1L, "<X>", IngredientType.BASE_CREAM)));
        mvc.perform(get("/cook/ingredients").with(user("cook").roles("COOK"))).andExpect(status().isOk())
            .andExpect(content().string(containsString("&lt;X&gt;")))
            .andExpect(content().string(containsString("Smotanový základ")));
        mvc.perform(get("/cook/ingredients/new").with(user("cook").roles("COOK"))).andExpect(status().isOk())
            .andExpect(content().string(containsString("_csrf")));
    }

    @Test
    void savesAndDeletes() throws Exception {
        for (String path : List.of("/new", "/1/edit", "/1/delete")) {
            mvc.perform(post("/cook/ingredients" + path).with(user("cook").roles("COOK")).with(csrf()).param("name", "Test").param("type", "VEGAN"))
                .andExpect(redirectedUrl("/cook/ingredients")).andExpect(flash().attributeExists("successMessage"));
        }
        verify(service).create(any());
        verify(service).update(any(), any());
        verify(service).delete(1L);
    }

    @Test
    void reportsNameErrorsNextToTheFieldAndKeepsInput() throws Exception {
        mvc.perform(post("/cook/ingredients/new").with(user("cook").roles("COOK")).with(csrf()).param("name", "  ").param("type", "VEGAN"))
            .andExpect(status().isOk()).andExpect(content().string(containsString("Zadajte názov ingrediencie.")))
            .andExpect(content().string(containsString("aria-describedby=\"name-error\"")));
        mvc.perform(post("/cook/ingredients/new").with(user("cook").roles("COOK")).with(csrf()).param("name", "x".repeat(101)).param("type", "VEGAN"))
            .andExpect(content().string(containsString("Názov môže mať najviac 100 znakov.")));
        verify(service, never()).create(any());
        doThrow(new CookPizzaService.FormError("name", "Názov už existuje.")).when(service).create(any());
        mvc.perform(post("/cook/ingredients/new").with(user("cook").roles("COOK")).with(csrf()).param("name", "Test").param("type", "VEGAN"))
            .andExpect(status().isOk()).andExpect(content().string(containsString("Názov už existuje.")))
            .andExpect(content().string(containsString("value=\"Test\"")));
    }

    @Test
    void reportsMissingInvalidAndRejectedTypeNextToTheField() throws Exception {
        mvc.perform(post("/cook/ingredients/new").with(user("cook").roles("COOK")).with(csrf()).param("name", "Syr").param("type", ""))
            .andExpect(status().isOk()).andExpect(content().string(containsString("Vyberte typ ingrediencie.")));
        mvc.perform(post("/cook/ingredients/new").with(user("cook").roles("COOK")).with(csrf()).param("name", "Syr").param("type", "FISH"))
            .andExpect(status().isOk()).andExpect(content().string(containsString("Vyberte platný typ ingrediencie.")))
            .andExpect(content().string(containsString("id=\"type-error\"")));
        verify(service, never()).create(any());
        doThrow(new CookPizzaService.FormError("type", "Typ nemožno zmeniť.")).when(service).update(any(), any());
        mvc.perform(post("/cook/ingredients/1/edit").with(user("cook").roles("COOK")).with(csrf()).param("name", "Syr").param("type", "MEAT"))
            .andExpect(status().isOk()).andExpect(content().string(containsString("Typ nemožno zmeniť.")))
            .andExpect(content().string(containsString("<option value=\"MEAT\" selected=\"selected\">Mäsová</option>")));
    }

    @Test
    void refusedDeleteShowsMessageAndMissingIdIsNotFound() throws Exception {
        doThrow(new CookPizzaService.FormError("name", "Používa ju pizza.")).when(service).delete(1L);
        mvc.perform(post("/cook/ingredients/1/delete").with(user("cook").roles("COOK")).with(csrf()))
            .andExpect(redirectedUrl("/cook/ingredients")).andExpect(flash().attribute("errorMessage", "Používa ju pizza."));
        doThrow(new ResponseStatusException(HttpStatus.NOT_FOUND)).when(service).requireExisting(99L);
        mvc.perform(post("/cook/ingredients/99/edit").with(user("cook").roles("COOK")).with(csrf()).param("name", ""))
            .andExpect(status().isNotFound());
    }
}
