package sk.ukf.pizzeria;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;

import jakarta.servlet.http.HttpSession;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.List;
import java.math.BigDecimal;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import sk.ukf.pizzeria.dto.PizzaOffer;
import sk.ukf.pizzeria.entity.AppUser;
import sk.ukf.pizzeria.entity.UserRole;
import sk.ukf.pizzeria.config.SecurityConfig;
import sk.ukf.pizzeria.config.StaticResourcesConfig;
import sk.ukf.pizzeria.controller.AuthController;
import sk.ukf.pizzeria.controller.HomeController;
import sk.ukf.pizzeria.controller.ProfileController;
import sk.ukf.pizzeria.repository.AppUserRepository;
import sk.ukf.pizzeria.security.AppPrincipal;
import sk.ukf.pizzeria.service.DatabaseUserDetailsService;
import sk.ukf.pizzeria.service.RegistrationService;
import sk.ukf.pizzeria.service.ProfileService;
import sk.ukf.pizzeria.service.PizzaOfferService;

@WebMvcTest({AuthController.class, HomeController.class, ProfileController.class})
@Import({SecurityConfig.class, StaticResourcesConfig.class, DatabaseUserDetailsService.class, RegistrationService.class, ProfileService.class,
    SecurityIntegrationTests.ErrorPageTestController.class})
class SecurityIntegrationTests {
    @Controller
    static class ErrorPageTestController {
        @GetMapping("/test/render-error/{code}")
        String render(@PathVariable String code) {
            return "error/" + code;
        }
    }

    @Autowired private WebApplicationContext context;
    @MockitoBean private AppUserRepository users;
    @MockitoBean private PizzaOfferService offers;
    @Autowired private PasswordEncoder passwords;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        when(offers.list(nullable(String.class), nullable(String.class)))
            .thenReturn(new PizzaOffer.Listing("", null, List.of(), List.of()));
        when(offers.detail("test")).thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND));
        Map<String, AppUser> accounts = new LinkedHashMap<>();
        AtomicLong nextId = new AtomicLong();
        when(users.saveAndFlush(any(AppUser.class))).thenAnswer(invocation -> {
            AppUser account = invocation.getArgument(0);
            ReflectionTestUtils.setField(account, "id", nextId.incrementAndGet());
            accounts.put(account.getEmail(), account);
            return account;
        });
        when(users.findByEmail(any(String.class))).thenAnswer(invocation ->
            Optional.ofNullable(accounts.get(invocation.getArgument(0))));
        when(users.findByEmailIgnoreCase(any(String.class))).thenAnswer(invocation ->
            accounts.values().stream().filter(account -> account.getEmail().equalsIgnoreCase(invocation.getArgument(0))).findFirst());
        when(users.existsByEmailIgnoreCase(any(String.class))).thenAnswer(invocation ->
            accounts.values().stream().anyMatch(account -> account.getEmail().equalsIgnoreCase(invocation.getArgument(0))));
        when(users.findByIdAndEnabledTrueAndDeletedAtIsNull(any(Long.class))).thenAnswer(invocation ->
            accounts.values().stream().filter(account -> account.getId().equals(invocation.getArgument(0))
                && account.getEnabled() && account.getDeletedAt() == null).findFirst());
        when(users.findLockedByIdAndEnabledTrueAndDeletedAtIsNull(any(Long.class))).thenAnswer(invocation ->
            accounts.values().stream().filter(account -> account.getId().equals(invocation.getArgument(0))
                && account.getEnabled() && account.getDeletedAt() == null).findFirst());
    }

    @Test
    void rendersPublicOfferAndEscapesPizzaData() throws Exception {
        PizzaOffer.Tag tag = new PizzaOffer.Tag(3L, "Klasická");
        PizzaOffer.Card card = new PizzaOffer.Card("<Pizza>", "pizza", "/images/my%20pizza.png",
            List.of(tag), new BigDecimal("7.50"));
        when(offers.list("pizza", "3")).thenReturn(new PizzaOffer.Listing("pizza", 3L, List.of(tag), List.of(card)));
        mvc.perform(get("/menu").param("search", "pizza").param("tag", "3"))
            .andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("&lt;Pizza&gt;")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("7,50")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("/pizza/pizza")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("/images/my%20pizza.png")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Klasická")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("name=\"tag\"")));

        when(offers.detail("pizza")).thenReturn(new PizzaOffer.Detail("<Pizza>", "Popis <script>", null,
            List.of("Bazalka"), List.of("Paradajkový základ"),
            List.of(new PizzaOffer.Variant(1L, "Malá", (short) 25, new BigDecimal("7.50"))), "VEGAN"));
        mvc.perform(get("/pizza/pizza"))
            .andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("&lt;Pizza&gt;")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Popis &lt;script&gt;")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Paradajkový základ")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("VEGAN")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("pizza-placeholder")));
        mvc.perform(get("/pizza/pizza").with(user("customer").roles("CUSTOMER")))
            .andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("name=\"variantId\"")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("action=\"/cart/items\"")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("_csrf")));
    }

    @Test
    void registersCustomerAndAuthenticatesWithNormalizedEmail() throws Exception {
        String email = "test-" + UUID.randomUUID() + "@example.sk";
        mvc.perform(post("/register").with(csrf())
                .param("firstName", " Jana ").param("lastName", " Nováková ")
                .param("email", " " + email.toUpperCase() + " ")
                .param("password", "Bezpecne1!").param("passwordConfirmation", "Bezpecne1!")
                .param("role", "COOK").param("enabled", "false"))
            .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login"));
        AppUser saved = users.findByEmail(email).orElseThrow();
        assertEquals(UserRole.CUSTOMER, saved.getRole());
        assertTrue(saved.getEnabled());
        assertEquals("Jana", saved.getFirstName());
        assertTrue(passwords.matches("Bezpecne1!", saved.getPasswordHash()));
        assertFalse(saved.getPasswordHash().equals("Bezpecne1!"));

        HttpSession session = mvc.perform(post("/login").with(csrf())
                .param("email", " " + email.toUpperCase() + " ").param("password", "Bezpecne1!"))
            .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/"))
            .andReturn().getRequest().getSession(false);
        assertNotNull(session);
        SecurityContext securityContext = (SecurityContext) session.getAttribute(
            HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        AppPrincipal principal = (AppPrincipal) securityContext.getAuthentication().getPrincipal();
        assertEquals(saved.getId(), principal.getId());
        assertEquals(email, principal.getUsername());
        mvc.perform(get("/menu").session((MockHttpSession) session))
            .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("Jana Nováková")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("_csrf")));
        mvc.perform(post("/logout").session((MockHttpSession) session)).andExpect(status().isForbidden());
        mvc.perform(post("/logout").session((MockHttpSession) session).with(csrf()))
            .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login?logout"));
    }

    @Test
    void rejectsDisabledAndDeletedUsers() throws Exception {
        AppUser disabled = createUser(false, false);
        AppUser deleted = createUser(true, true);
        for (AppUser account : new AppUser[] {disabled, deleted}) {
            mvc.perform(post("/login").with(csrf()).param("email", account.getEmail()).param("password", "heslo123"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login?error"));
        }
    }

    @Test
    void acceptsBcryptLimitAndRejectsLongerLoginPassword() throws Exception {
        String password = "a".repeat(72);
        AppUser account = createUser(true, false);
        account.setPasswordHash(passwords.encode(password));
        mvc.perform(post("/login").with(csrf()).param("email", account.getEmail()).param("password", password))
            .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/"));
        mvc.perform(post("/login").with(csrf()).param("email", account.getEmail()).param("password", password + "x"))
            .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login?error"));
    }

    @Test
    void enforcesRegistrationPasswordLengthBoundaries() throws Exception {
        for (int length : new int[] {8, 72}) {
            String password = "Aa1!" + "a".repeat(length - 4);
            mvc.perform(post("/register").with(csrf())
                    .param("firstName", "Test").param("lastName", "Test")
                    .param("email", "length-" + length + "-" + UUID.randomUUID() + "@example.sk")
                    .param("password", password).param("passwordConfirmation", password))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login"));
        }
        for (int length : new int[] {7, 73}) {
            String password = "a".repeat(length);
            mvc.perform(post("/register").with(csrf())
                    .param("firstName", "Test").param("lastName", "Test")
                    .param("email", "invalid-" + length + "-" + UUID.randomUUID() + "@example.sk")
                    .param("password", password).param("passwordConfirmation", password))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(length == 7 ? "aspoň 8 znakov" : "najviac 72 bajtov")));
        }
    }

    @Test
    void displaysAllPasswordRuleFailures() throws Exception {
        mvc.perform(post("/register").with(csrf())
                .param("firstName", "Test").param("lastName", "Test")
                .param("email", "rules@example.sk").param("password", "aaa")
                .param("passwordConfirmation", "aaa"))
            .andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("aspoň 8 znakov")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("veľké písmeno")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("číslicu")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("symbol")));
        mvc.perform(post("/register").with(csrf())
                .param("firstName", "Test").param("lastName", "Test")
                .param("email", "rules@example.sk").param("password", "AAAAAAA1!")
                .param("passwordConfirmation", "AAAAAAA1!"))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("malé písmeno")));
    }

    @Test
    void profileRequiresCurrentPasswordAndChangesOnlyAuthenticatedAccount() throws Exception {
        AppUser account = createUser(true, false);
        AppUser other = createUser(true, false);
        AppPrincipal principal = new AppPrincipal(account);
        mvc.perform(get("/profile")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/profile").with(user(principal)))
            .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString(account.getEmail())))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Zmena hesla")));
        mvc.perform(post("/profile/password").with(user(principal)).with(csrf())
                .param("oldPassword", "wrong").param("newPassword", "Noveheslo1!")
                .param("passwordConfirmation", "Noveheslo1!").param("userId", other.getId().toString()))
            .andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Súčasné heslo nie je správne.")));
        assertTrue(passwords.matches("heslo123", account.getPasswordHash()));
        mvc.perform(post("/profile/password").with(user(principal)).with(csrf())
                .param("oldPassword", "heslo123").param("newPassword", "weak")
                .param("passwordConfirmation", "weak"))
            .andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("veľké písmeno")));
        assertTrue(passwords.matches("heslo123", account.getPasswordHash()));
        mvc.perform(post("/profile/password").with(user(principal)).with(csrf())
                .param("oldPassword", "heslo123").param("newPassword", "Noveheslo1!")
                .param("passwordConfirmation", "Noveheslo1!").param("userId", other.getId().toString()))
            .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login"))
            .andExpect(flash().attributeExists("successMessage"));
        assertTrue(passwords.matches("Noveheslo1!", account.getPasswordHash()));
        assertTrue(passwords.matches("heslo123", other.getPasswordHash()));
        mvc.perform(post("/profile/password").with(user(principal))).andExpect(status().isForbidden());
    }

    @Test
    void rendersRoleNavigationFlashAndErrorPages() throws Exception {
        mvc.perform(get("/menu").with(user("cook").roles("COOK")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Kuchyňa")))
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Košík"))));
        mvc.perform(get("/login").flashAttr("successMessage", "Hotovo").flashAttr("errorMessage", "Chyba"))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("toast-success")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("toast-error")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("<dialog")));
        for (String code : new String[] {"400", "403", "404", "500"}) {
            mvc.perform(get("/test/render-error/" + code).with(user("tester")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Chyba " + code)))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Späť na úvod")));
        }
    }

    @Test
    void changingPasswordEndsCurrentSessionAndRequiresNewPassword() throws Exception {
        AppUser account = createUser(true, false);
        MockHttpSession session = (MockHttpSession) mvc.perform(post("/login").with(csrf())
                .param("email", account.getEmail()).param("password", "heslo123"))
            .andExpect(redirectedUrl("/")).andReturn().getRequest().getSession(false);
        assertNotNull(session);
        mvc.perform(post("/profile/password").session(session).with(csrf())
                .param("oldPassword", "heslo123").param("newPassword", "Noveheslo1!")
                .param("passwordConfirmation", "Noveheslo1!"))
            .andExpect(redirectedUrl("/login")).andExpect(flash().attributeExists("successMessage"));
        assertTrue(session.isInvalid());
        mvc.perform(post("/login").with(csrf()).param("email", account.getEmail()).param("password", "heslo123"))
            .andExpect(redirectedUrl("/login?error"));
        mvc.perform(post("/login").with(csrf()).param("email", account.getEmail()).param("password", "Noveheslo1!"))
            .andExpect(redirectedUrl("/"));
    }

    @Test
    void validatesRegistrationAndDuplicateEmail() throws Exception {
        AppUser existing = createUser(true, false);
        mvc.perform(get("/register")).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("_csrf")));
        mvc.perform(get("/login")).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("_csrf")));
        mvc.perform(post("/register").with(csrf()).param("firstName", " ").param("lastName", "Test")
                .param("email", existing.getEmail().toUpperCase()).param("password", "short")
                .param("passwordConfirmation", "different"))
            .andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Tento e-mail je už zaregistrovaný.")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Heslá sa nezhodujú.")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Zadajte meno.")));
        mvc.perform(post("/register").with(csrf()).param("firstName", "Test").param("lastName", "Test")
                .param("email", "valid-" + UUID.randomUUID() + "@example.sk")
                .param("password", "á".repeat(37)).param("passwordConfirmation", "á".repeat(37)))
            .andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("najviac 72 bajtov")));
        mvc.perform(post("/register")).andExpect(status().isForbidden());
        mvc.perform(post("/login").param("email", existing.getEmail()).param("password", "heslo123"))
            .andExpect(status().isForbidden());
    }

    @Test
    void enforcesUrlRolesAndAuthentication() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk());
        mvc.perform(get("/cart")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/unknown")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/cart").with(user("x").roles("COOK"))).andExpect(status().isForbidden());
        mvc.perform(get("/orders/1").with(user("x").roles("COURIER"))).andExpect(status().isForbidden());
        mvc.perform(get("/cook/test").with(user("x").roles("CUSTOMER"))).andExpect(status().isForbidden());
        mvc.perform(get("/courier/test").with(user("x").roles("COOK"))).andExpect(status().isForbidden());
        mvc.perform(get("/cart").with(user("x").roles("CUSTOMER"))).andExpect(status().isNotFound());
        mvc.perform(get("/orders/test").with(user("x").roles("CUSTOMER"))).andExpect(status().isNotFound());
        mvc.perform(get("/cook/test").with(user("x").roles("COOK"))).andExpect(status().isNotFound());
        mvc.perform(get("/courier/test").with(user("x").roles("COURIER"))).andExpect(status().isNotFound());
        mvc.perform(get("/pizza/test")).andExpect(status().isNotFound());
        mvc.perform(get("/css/test.css")).andExpect(status().isNotFound());
        mvc.perform(get("/js/test.js")).andExpect(status().isNotFound());
    }

    @Test
    void homeAndPublicAssetsAreAccessibleWithoutLogin() throws Exception {
        mvc.perform(get("/"))
            .andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Pozrieť ponuku")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"/menu\"")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("three@0.170.0")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"home-title\"")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"objavte\"")));
        mvc.perform(get("/").param("search", "pizza").param("tag", "3"))
            .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/menu?search=pizza&tag=3"));
        mvc.perform(get("/menu")).andExpect(status().isOk());
        mvc.perform(get("/about")).andExpect(status().isOk());
        mvc.perform(get("/contact")).andExpect(status().isOk());
        mvc.perform(get("/js/home.js")).andExpect(status().isOk());
        mvc.perform(get("/css/home.css")).andExpect(status().isOk());
        for (int i = 1; i <= 5; i++) {
            mvc.perform(head("/models/pizza" + i + ".glb")).andExpect(status().isOk());
        }
        mvc.perform(get("/models/pizza6.glb")).andExpect(status().isNotFound());
        mvc.perform(get("/models/pizza7.glb")).andExpect(status().isNotFound());
    }

    private AppUser createUser(boolean enabled, boolean deleted) {
        AppUser user = new AppUser();
        user.setFirstName("Test");
        user.setLastName("Používateľ");
        user.setEmail("auth-" + UUID.randomUUID() + "@example.sk");
        user.setPasswordHash(passwords.encode("heslo123"));
        user.setEnabled(enabled);
        user.setDeletedAt(deleted ? LocalDateTime.now() : null);
        return users.saveAndFlush(user);
    }
}
