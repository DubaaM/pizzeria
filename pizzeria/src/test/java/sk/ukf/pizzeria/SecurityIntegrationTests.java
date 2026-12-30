package sk.ukf.pizzeria;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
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
import java.util.regex.Pattern;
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
import sk.ukf.pizzeria.controller.AuthController;
import sk.ukf.pizzeria.controller.HomeController;
import sk.ukf.pizzeria.controller.ProfileController;
import sk.ukf.pizzeria.repository.AppUserRepository;
import sk.ukf.pizzeria.security.AppPrincipal;
import sk.ukf.pizzeria.service.CartService;
import sk.ukf.pizzeria.service.DatabaseUserDetailsService;
import sk.ukf.pizzeria.service.RegistrationService;
import sk.ukf.pizzeria.service.ProfileService;
import sk.ukf.pizzeria.service.PizzaOfferService;

@WebMvcTest({AuthController.class, HomeController.class, ProfileController.class})
@Import({SecurityConfig.class, DatabaseUserDetailsService.class, RegistrationService.class, ProfileService.class,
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
    @MockitoBean private CartService cart;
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
            List.of(tag), new BigDecimal("7.50"), List.of("Bazalka", "<Syr>"), "VEGETARIAN", List.of());
        when(offers.list("pizza", "3")).thenReturn(new PizzaOffer.Listing("pizza", 3L, List.of(tag), List.of(card)));
        mvc.perform(get("/menu").param("search", "pizza").param("tag", "3"))
            .andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("&lt;Pizza&gt;")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("7,50")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("/pizza/pizza")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Bazalka, &lt;Syr&gt;")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Vegetariánska")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("/images/my%20pizza.png")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Klasická")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("name=\"tag\"")));

        when(offers.detail("pizza")).thenReturn(new PizzaOffer.Detail("<Pizza>", "sampinonova", "Popis <script>", null,
            List.of("Bazalka"), List.of("Paradajkový základ"),
            List.of(new PizzaOffer.Variant(1L, "Malá", (short) 25, new BigDecimal("7.50"))), "VEGAN"));
        mvc.perform(get("/pizza/pizza"))
            .andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("&lt;Pizza&gt;")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Popis &lt;script&gt;")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("/images/sampinonova.webp")))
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
            .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("Jana Nováková")));
        mvc.perform(get("/profile").session((MockHttpSession) session))
            .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("action=\"/logout\"")))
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
    void employeesStartOnTheirOwnPageEvenWhenTheyWantedAnother() throws Exception {
        for (var home : Map.of(UserRole.COOK, "/cook/orders", UserRole.COURIER, "/courier").entrySet()) {
            AppUser account = createUser(true, false);
            account.setRole(home.getKey());
            login(account, new MockHttpSession(), home.getValue());

            MockHttpSession session = new MockHttpSession();
            mvc.perform(get("/profile").session(session)).andExpect(redirectedUrl("/login"));
            assertNotNull(session.getAttribute("SPRING_SECURITY_SAVED_REQUEST"));
            login(account, session, home.getValue());
            assertNull(session.getAttribute("SPRING_SECURITY_SAVED_REQUEST"));
        }
    }

    @Test
    void customerContinuesToTheOriginalPageOrHome() throws Exception {
        AppUser account = createUser(true, false);
        login(account, new MockHttpSession(), "/");
        MockHttpSession session = new MockHttpSession();
        mvc.perform(get("/orders/checkout").session(session)).andExpect(redirectedUrl("/login"));
        login(account, session, "http://localhost/orders/checkout?continue");
    }

    @Test
    void homeRedirectsOnlyEmployeesAndOtherPublicPagesStayPublic() throws Exception {
        for (var home : Map.of("COOK", "/cook/orders", "COURIER", "/courier").entrySet()) {
            mvc.perform(get("/").with(user("x").roles(home.getKey()))).andExpect(redirectedUrl(home.getValue()));
            mvc.perform(get("/").param("search", "pizza").with(user("x").roles(home.getKey())))
                .andExpect(redirectedUrl(home.getValue()));
        }
        mvc.perform(get("/").with(user("x").roles("CUSTOMER"))).andExpect(status().isOk());
        for (String page : new String[] {"/menu", "/about", "/contact", "/login", "/register"}) {
            mvc.perform(get(page)).andExpect(status().isOk());
            for (String role : new String[] {"CUSTOMER", "COOK", "COURIER"}) {
                mvc.perform(get(page).with(user("x").roles(role))).andExpect(status().isOk());
            }
        }
    }

    @Test
    void menuReturnsOnlyTheCardsToItsScript() throws Exception {
        PizzaOffer.Tag tag = new PizzaOffer.Tag(3L, "Klasická");
        when(offers.list("<x>", "3")).thenReturn(new PizzaOffer.Listing("<x>", 3L, List.of(tag), List.of()));
        String page = mvc.perform(get("/menu").param("search", "<x>").param("tag", "3"))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(page.contains("value=\"&lt;x&gt;\"") && page.contains("Počet nájdených pízz: 0"));
        assertTrue(page.contains("data-tag=\"3\"") && page.contains("data-tag=\"\"") && page.contains("Všetky"), page);
        assertEquals(2, page.split("aria-current=\"true\"", -1).length);
        String part = mvc.perform(get("/menu").param("search", "<x>").param("tag", "3")
                .header("X-Requested-With", "XMLHttpRequest"))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(part.strip().startsWith("<div class=\"menu-results\" id=\"menu-results\""), part);
        assertTrue(part.contains("data-count=\"0\"") && part.contains("Nenašli sme žiadnu pizzu")
            && part.contains("href=\"/menu\"") && part.contains("Zrušiť filtre"), part);
        assertFalse(part.contains("<html") || part.contains("<header") || part.contains("menu-search"), part);
        // Nothing can be reset when the offer itself is empty.
        assertFalse(mvc.perform(get("/menu")).andReturn().getResponse().getContentAsString().contains("Zrušiť filtre"));
    }

    @Test
    void homeShowsFeaturedPizzasAndAFallbackPicture() throws Exception {
        when(offers.showcase()).thenReturn(List.of(new PizzaOffer.Slide("<Pizza>", "sampinonova", null)));
        mvc.perform(get("/")).andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Ochutnajte najlepšiu pizzu")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("class=\"hero-pizza\"")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("/images/margherita.webp")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("&lt;Pizza&gt;")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("/images/sampinonova.webp")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"/pizza/sampinonova\"")))
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("8,50"))))
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Vegánska"))))
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Vybrať a pridať"))));
        for (String image : new String[] {"margherita", "sampinonova"}) {
            mvc.perform(head("/images/" + image + ".webp")).andExpect(status().isOk());
        }
    }

    @Test
    void cardOffersSizesToCustomersAndLoginToGuests() throws Exception {
        PizzaOffer.Card card = new PizzaOffer.Card("<Pizza>", "pizza", null, List.of(), new BigDecimal("7.50"),
            List.of("Bazalka", "Syr"), null, List.of(new PizzaOffer.Variant(1L, "Malá", (short) 25, new BigDecimal("7.50")),
                new PizzaOffer.Variant(2L, "Stredná", (short) 32, new BigDecimal("9.50")),
                new PizzaOffer.Variant(3L, "Veľká", (short) 40, new BigDecimal("12.50"))));
        when(offers.list(any(), any())).thenReturn(new PizzaOffer.Listing("", null, List.of(), List.of(card)));
        for (String role : new String[] {null, "CUSTOMER", "COOK", "COURIER"}) {
            var request = get("/menu");
            if (role != null) request.with(user("x").roles(role));
            String page = mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            boolean customer = "CUSTOMER".equals(role);
            assertEquals(customer, page.contains("data-add-link=\"sizes\""), role);
            assertEquals(role == null, page.contains("data-add-link=\"login\""), role);
            assertEquals(customer, page.contains("id=\"mini-cart\""), role);
            assertEquals(customer ? 4 : 1, page.split("name=\"variantId\"", -1).length, role);
            // Works without JavaScript: the link still leads to the pizza.
            assertTrue(page.contains("Vybrať a pridať</a>"), role);
            if (customer) {
                // A dialog without the open attribute is not displayed.
                String dialog = page.substring(page.indexOf("<dialog class=\"size-dialog\""));
                dialog = dialog.substring(0, dialog.indexOf("</dialog>"));
                assertFalse(dialog.substring(0, dialog.indexOf('>')).contains("open"));
                assertTrue(dialog.contains("_csrf") && dialog.contains("&lt;Pizza&gt;") && dialog.contains("12,50 €")
                    && dialog.contains("Bazalka, Syr") && dialog.contains("/images/pizza.webp"), dialog);
                assertEquals(2, dialog.split("checked=\"checked\"", -1).length);
                for (String label : List.of("Zavrieť", "Znížiť počet", "Zvýšiť počet")) {
                    assertTrue(dialog.contains("aria-label=\"" + label + "\""), label);
                }
            }
        }
    }

    @Test
    void headerShowsTheCartCountOnlyToCustomers() throws Exception {
        AppUser customer = createUser(true, false);
        when(cart.count(customer.getId())).thenReturn(7L);
        mvc.perform(get("/about").with(user(new AppPrincipal(customer))))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("<span class=\"cart-count\">7</span>")));
        AppUser cook = createUser(true, false);
        cook.setRole(UserRole.COOK);
        mvc.perform(get("/about").with(user(new AppPrincipal(cook))))
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("cart-count"))));
        mvc.perform(get("/about"))
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("cart-count"))));
        verify(cart, never()).count(cook.getId());
    }

    @Test
    void headerHasGlassBackgroundWithoutScriptAndNamesItsIcons() throws Exception {
        // The transparent state (is-top) may be added only by app.js, never by the server.
        for (String page : new String[] {"/menu", "/about"}) {
            mvc.perform(get(page)).andExpect(content().string(
                org.hamcrest.Matchers.containsString("<header class=\"site-header\" id=\"site-header\">")));
            for (String role : new String[] {"CUSTOMER", "COOK", "COURIER"}) {
                mvc.perform(get(page).with(user("x").roles(role)))
                    .andExpect(content().string(org.hamcrest.Matchers.containsString("<header class=\"site-header\" id=\"site-header\">")))
                    .andExpect(content().string(org.hamcrest.Matchers.containsString("aria-label=\"Môj profil\"")));
            }
        }
        AppUser customer = createUser(true, false);
        when(cart.count(customer.getId())).thenReturn(3L);
        mvc.perform(get("/about").with(user(new AppPrincipal(customer))))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("aria-label=\"Košík, počet kusov: 3\"")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("aria-label=\"Môj profil\"")));
    }

    @Test
    void hamburgerButtonIsAccessibleAndHiddenUntilTheScriptShowsIt() throws Exception {
        for (String role : new String[] {null, "CUSTOMER", "COOK", "COURIER"}) {
            var request = get("/about");
            if (role != null) request.with(user("x").roles(role));
            String page = mvc.perform(request).andReturn().getResponse().getContentAsString();
            String button = page.substring(page.indexOf("<button type=\"button\" class=\"menu-toggle\""));
            button = button.substring(0, button.indexOf('>') + 1);
            for (String attribute : List.of("aria-label=\"Otvoriť menu\"", "aria-expanded=\"false\"",
                    "aria-controls=\"main-menu\"", " hidden>")) {
                assertTrue(button.contains(attribute), role + ": " + button);
            }
            String panel = page.substring(page.indexOf("id=\"main-menu\""), page.indexOf("class=\"nav-actions\""));
            assertFalse(panel.contains("href=\"/cart\"") || panel.contains("href=\"/profile\""), role);
            assertEquals(role == null || role.equals("CUSTOMER"), panel.contains("href=\"/contact\""), role);
        }
    }

    @Test
    void profileOffersLogoutToEveryoneAndOrdersOnlyToCustomers() throws Exception {
        for (UserRole role : UserRole.values()) {
            AppUser account = createUser(true, false);
            account.setRole(role);
            String page = mvc.perform(get("/profile").with(user(new AppPrincipal(account))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertEquals(role == UserRole.CUSTOMER, page.contains("href=\"/orders\""), role.name());
            String logout = page.substring(page.indexOf("action=\"/logout\""));
            logout = logout.substring(0, logout.indexOf("</form>"));
            assertTrue(logout.contains("method=\"post\"") && logout.contains("name=\"_csrf\"")
                && logout.contains("Odhlásiť sa"), role.name());
        }
    }

    @Test
    void navigationShowsExactlyTheLinksOfTheRole() throws Exception {
        assertEquals(List.of("/menu", "/about", "/login", "/register", "/contact"), navigation(null));
        assertEquals(List.of("/menu", "/about", "/contact", "/cart", "/profile"), navigation("CUSTOMER"));
        assertEquals(List.of("/cook/orders", "/cook/pizzas", "/cook/ingredients", "/cook/tags", "/profile"),
            navigation("COOK"));
        assertEquals(List.of("/courier", "/profile"), navigation("COURIER"));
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
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("three"))))
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("importmap"))))
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("home.js"))))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"home-title\"")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"objavte\"")));
        mvc.perform(get("/").param("search", "pizza").param("tag", "3"))
            .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/menu?search=pizza&tag=3"));
        mvc.perform(get("/menu")).andExpect(status().isOk());
        mvc.perform(get("/about")).andExpect(status().isOk());
        mvc.perform(get("/contact")).andExpect(status().isOk());
        mvc.perform(get("/js/pizza-carousel.js")).andExpect(status().isOk());
        mvc.perform(get("/css/style.css")).andExpect(status().isOk());
    }

    @Test
    void galleryIsOnlyOnTheHomePageAndShowsAllPhotosWithoutTheScript() throws Exception {
        String page = mvc.perform(get("/")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        int start = page.indexOf("id=\"gallery-title\">Naše fotky</h2>");
        assertTrue(page.indexOf("id=\"objavte\"") < start && start < page.indexOf("<footer"), page);
        String gallery = page.substring(start, page.indexOf("</section>", start));
        List<String> photos = Pattern.compile("<img [^>]*>").matcher(gallery).results().map(match -> match.group()).toList();
        assertEquals(9, photos.size());
        for (int i = 0; i < photos.size(); i++) {
            String address = "/images/gallery/photo" + (i + 1) + ".webp";
            assertTrue(photos.get(i).contains("src=\"" + address + "\"")
                && photos.get(i).matches(".* alt=\"[^\"]{10,}\" width=\"1000\" height=\"1000\" loading=\"lazy\">"), photos.get(i));
            mvc.perform(get(address)).andExpect(status().isOk());
        }
        assertFalse(gallery.contains("<li hidden"), gallery);
        assertTrue(gallery.contains("id=\"gallery-more\" hidden>Zobraziť viac</button>"), gallery);
        assertTrue(page.contains("src=\"/js/gallery.js\""));
        mvc.perform(get("/js/gallery.js")).andExpect(status().isOk());
        for (String other : List.of("/menu", "/about", "/contact")) {
            mvc.perform(get(other)).andExpect(content().string(
                org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("gallery"))));
        }
    }

    private void login(AppUser account, MockHttpSession session, String target) throws Exception {
        mvc.perform(post("/login").session(session).with(csrf())
                .param("email", account.getEmail()).param("password", "heslo123"))
            .andExpect(redirectedUrl(target));
    }

    /** Targets of the links and forms inside the main menu, in the order of the page. */
    private List<String> navigation(String role) throws Exception {
        var request = get("/about");
        if (role != null) request.with(user("x").roles(role));
        String page = mvc.perform(request).andReturn().getResponse().getContentAsString();
        String menu = page.substring(page.indexOf("<nav"), page.indexOf("</nav>"));
        return Pattern.compile("(?:href|action)=\"([^\"]*)\"").matcher(menu).results()
            .map(match -> match.group(1)).toList();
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
