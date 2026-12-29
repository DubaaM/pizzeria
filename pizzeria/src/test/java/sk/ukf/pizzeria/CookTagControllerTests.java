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
import sk.ukf.pizzeria.controller.CookTagController;
import sk.ukf.pizzeria.dto.CookTagView;
import sk.ukf.pizzeria.service.CartService;
import sk.ukf.pizzeria.service.CookTagService;
import sk.ukf.pizzeria.service.CookPizzaService;

@WebMvcTest(CookTagController.class)
@Import(SecurityConfig.class)
class CookTagControllerTests {
    @Autowired private MockMvc mvc;
    @MockitoBean private CookTagService service;
    @MockitoBean private CartService cart;

    @Test
    void onlyCookWithCsrfMayChangeData() throws Exception {
        for (String role : List.of("CUSTOMER", "COURIER")) {
            mvc.perform(get("/cook/tags").with(user("other").roles(role))).andExpect(status().isForbidden());
            for (String path : List.of("/new", "/1/edit", "/1/delete")) {
                mvc.perform(post("/cook/tags" + path).with(user("other").roles(role)).with(csrf()).param("name", "Test"))
                    .andExpect(status().isForbidden());
            }
        }
        mvc.perform(get("/cook/tags")).andExpect(redirectedUrl("/login"));
        for (String path : List.of("/new", "/1/edit", "/1/delete")) {
            mvc.perform(post("/cook/tags" + path).with(user("cook").roles("COOK")).param("name", "Test"))
                .andExpect(status().isForbidden());
        }
        mvc.perform(get("/cook/tags/1/delete").with(user("cook").roles("COOK")))
            .andExpect(status().isMethodNotAllowed());
        verify(service, never()).create(any());
        verify(service, never()).update(any(), any());
        verify(service, never()).delete(any());
    }

    @Test
    void rendersEscapedListAndForm() throws Exception {
        when(service.list()).thenReturn(List.of(new CookTagView(1L, "<X>")));
        mvc.perform(get("/cook/tags").with(user("cook").roles("COOK"))).andExpect(status().isOk())
            .andExpect(content().string(containsString("&lt;X&gt;")));
        mvc.perform(get("/cook/tags/new").with(user("cook").roles("COOK"))).andExpect(status().isOk())
            .andExpect(content().string(containsString("_csrf")));
    }

    @Test
    void savesAndDeletes() throws Exception {
        for (String path : List.of("/new", "/1/edit", "/1/delete")) {
            mvc.perform(post("/cook/tags" + path).with(user("cook").roles("COOK")).with(csrf()).param("name", "Test"))
                .andExpect(redirectedUrl("/cook/tags")).andExpect(flash().attributeExists("successMessage"));
        }
        verify(service).create(any());
        verify(service).update(any(), any());
        verify(service).delete(1L);
    }

    @Test
    void reportsNameErrorsNextToTheFieldAndKeepsInput() throws Exception {
        mvc.perform(post("/cook/tags/new").with(user("cook").roles("COOK")).with(csrf()).param("name", "  "))
            .andExpect(status().isOk()).andExpect(content().string(containsString("Zadajte názov označenia.")))
            .andExpect(content().string(containsString("aria-describedby=\"name-error\"")));
        mvc.perform(post("/cook/tags/new").with(user("cook").roles("COOK")).with(csrf()).param("name", "x".repeat(61)))
            .andExpect(content().string(containsString("Názov môže mať najviac 60 znakov.")));
        verify(service, never()).create(any());
        doThrow(new CookPizzaService.FormError("name", "Názov už existuje.")).when(service).create(any());
        mvc.perform(post("/cook/tags/new").with(user("cook").roles("COOK")).with(csrf()).param("name", "Test"))
            .andExpect(status().isOk()).andExpect(content().string(containsString("Názov už existuje.")))
            .andExpect(content().string(containsString("value=\"Test\"")));
    }

    @Test
    void refusedDeleteShowsMessageAndMissingIdIsNotFound() throws Exception {
        doThrow(new CookPizzaService.FormError("name", "Používa ju pizza.")).when(service).delete(1L);
        mvc.perform(post("/cook/tags/1/delete").with(user("cook").roles("COOK")).with(csrf()))
            .andExpect(redirectedUrl("/cook/tags")).andExpect(flash().attribute("errorMessage", "Používa ju pizza."));
        doThrow(new ResponseStatusException(HttpStatus.NOT_FOUND)).when(service).requireExisting(99L);
        mvc.perform(post("/cook/tags/99/edit").with(user("cook").roles("COOK")).with(csrf()).param("name", ""))
            .andExpect(status().isNotFound());
    }
}
