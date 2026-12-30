package sk.ukf.pizzeria;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.stereotype.Controller;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.context.WebApplicationContext;
import sk.ukf.pizzeria.config.SecurityConfig;
import sk.ukf.pizzeria.controller.HomeController;
import sk.ukf.pizzeria.dto.PizzaOffer;
import sk.ukf.pizzeria.service.CartService;
import sk.ukf.pizzeria.service.PizzaOfferService;

@WebMvcTest(HomeController.class)
@Import({SecurityConfig.class, FooterTests.ErrorPageController.class})
class FooterTests {
    private static final ZoneId BRATISLAVA = ZoneId.of("Europe/Bratislava");
    private static final String ADDRESS = "Štefánikova trieda, 949 01 Nitra";
    private static final List<String> HOURS = List.of("Pondelok Zatvorené", "Utorok 11:00 – 21:00",
        "Streda 11:00 – 21:00", "Štvrtok 11:00 – 21:00", "Piatok 11:00 – 22:00", "Sobota 11:00 – 22:00",
        "Nedeľa 12:00 – 20:00");

    @Controller
    static class ErrorPageController {
        @GetMapping("/test/footer-error/{code}")
        String render(@PathVariable String code) {
            return "error/" + code;
        }
    }

    @Autowired private WebApplicationContext context;
    @MockitoBean private CartService cart;
    @MockitoBean private PizzaOfferService offers;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        when(offers.list(nullable(String.class), nullable(String.class)))
            .thenReturn(new PizzaOffer.Listing("", null, List.of(), List.of()));
    }

    @Test
    void guestsAndCustomersGetTheFullFooter() throws Exception {
        for (String role : new String[] {null, "CUSTOMER"}) {
            for (String address : List.of("/", "/menu", "/about")) {
                assertFullFooter(footer(page(address, role)));
            }
        }
    }

    @Test
    void cookAndCourierGetOnlyTheLastLine() throws Exception {
        for (String role : List.of("COOK", "COURIER")) {
            for (String address : List.of("/menu", "/about", "/contact")) {
                assertOnlyCopyright(footer(page(address, role)));
            }
        }
    }

    @Test
    void errorPagesOpenWithTheFooterOfTheRole() throws Exception {
        for (String code : List.of("400", "403", "404", "500")) {
            // The model of these pages has no contactPage flag.
            assertFullFooter(footer(page("/test/footer-error/" + code, "CUSTOMER")));
            assertOnlyCopyright(footer(page("/test/footer-error/" + code, "COOK")));
        }
    }

    @Test
    void contactPageShowsTheDetailsOnce() throws Exception {
        for (String role : new String[] {null, "CUSTOMER", "COOK", "COURIER"}) {
            String page = page("/contact", role);
            for (String text : List.of("Kontaktné údaje", "Otváracia doba", ">" + ADDRESS + "<", "href=\"tel:",
                    "href=\"mailto:", "Pondelok", "Zobraziť na mape", "Nájsť trasu", "aria-current=\"date\"")) {
                assertEquals(1, count(page, text), role + ": " + text);
                assertFalse(footer(page).contains(text), role + ": " + text);
            }
            assertFalse(page.contains("doplníme") || page.contains("Sme na sociálnych sieťach"));
        }
        String footer = footer(page("/contact", null));
        assertTrue(footer.contains("footer-top") && footer.contains("href=\"/menu\""), footer);
        assertFalse(footer.contains("footer-columns"), footer);
        assertCopyright(footer);
    }

    @Test
    void marksTheRightDayOnEveryDayOfTheWeek() throws Exception {
        // 4 January 2027 is a Monday.
        ZonedDateTime monday = ZonedDateTime.of(2027, 1, 4, 12, 0, 0, 0, BRATISLAVA);
        for (int day = 0; day < 7; day++) {
            assertEquals(List.of(HOURS.get(day)), markedDays(footer(pageAt(monday.plusDays(day).toInstant()))));
        }
    }

    @Test
    void dayAndYearFollowTheTimeInBratislava() throws Exception {
        // Still Thursday 31 December 2026 in UTC, already Friday 1 January 2027 in Bratislava.
        String footer = footer(pageAt(Instant.parse("2026-12-31T23:30:00Z")));
        assertEquals(List.of(HOURS.get(4)), markedDays(footer));
        assertTrue(text(footer).endsWith("© 2027 Pizzeria"), footer);
    }

    @Test
    void mapLinksContainTheEncodedAddressAndOtherSitesOpenSafely() throws Exception {
        String footer = footer(page("/about", null));
        String encoded = "%C5%A0tef%C3%A1nikova%20trieda";
        for (String start : List.of("https://www.google.com/maps/search/?api=1&amp;query=",
                "https://www.google.com/maps/dir/?api=1&amp;destination=")) {
            String link = footer.substring(footer.indexOf("href=\"" + start) + 6 + start.length());
            link = link.substring(0, link.indexOf('"'));
            assertTrue(link.startsWith(encoded) && link.chars().allMatch(c -> c > ' ' && c < 128), link);
            assertEquals(ADDRESS, URLDecoder.decode(link, StandardCharsets.UTF_8));
        }
        List<String> external = Pattern.compile("<a [^>]*href=\"https://[^>]*>").matcher(footer).results()
            .map(MatchResult::group).toList();
        assertEquals(5, external.size());
        for (String link : external) {
            assertTrue(link.contains("target=\"_blank\"") && link.contains("rel=\"noopener noreferrer\""), link);
        }
        assertFalse(footer.contains("<iframe") || footer.contains("<script"), footer);
    }

    private void assertFullFooter(String footer) {
        for (String part : List.of("href=\"/\"", "href=\"/menu\"", "href=\"/about\"", "href=\"/contact\"",
                "Kontaktné údaje", ADDRESS, "href=\"tel:+421900000000\"", "+421 900 000 000",
                "href=\"mailto:info@pizzeria.example\"", "Otváracia doba", "Sme na sociálnych sieťach",
                "https://www.instagram.com/", "https://www.facebook.com/", "\"https://www.google.com/\"",
                "Mapa", "Zobraziť na mape", "Nájsť trasu")) {
            assertTrue(footer.contains(part), part + " is missing: " + footer);
        }
        assertEquals(HOURS, days(footer, "<li[^>]*>(<span>.*?)</li>"));
        assertEquals(1, markedDays(footer).size());
        assertCopyright(footer);
    }

    private void assertOnlyCopyright(String footer) {
        assertFalse(footer.contains("<a ") || footer.contains("<h2") || footer.contains("<svg"), footer);
        assertTrue(text(footer).matches("© \\d{4} Pizzeria"), footer);
    }

    private void assertCopyright(String footer) {
        assertTrue(text(footer).matches(".*© \\d{4} Pizzeria"), footer);
    }

    private List<String> markedDays(String html) {
        return days(html, "<li aria-current=\"date\">(.*?)</li>");
    }

    private List<String> days(String html, String row) {
        return Pattern.compile(row).matcher(html).results().map(match -> text(match.group(1))).toList();
    }

    private String text(String html) {
        return html.replaceAll("</span><span>", " ").replaceAll("<[^>]*>", "").replaceAll("\\s+", " ").strip();
    }

    private int count(String page, String text) {
        return page.split(Pattern.quote(text), -1).length - 1;
    }

    private String footer(String page) {
        assertEquals(1, count(page, "<footer"));
        return page.substring(page.indexOf("<footer"), page.indexOf("</footer>") + "</footer>".length());
    }

    /** The page as it looks at the given moment. */
    private String pageAt(Instant moment) throws Exception {
        try (var clock = mockStatic(ZonedDateTime.class, CALLS_REAL_METHODS)) {
            ZonedDateTime now = moment.atZone(BRATISLAVA);
            clock.when(() -> ZonedDateTime.now(BRATISLAVA)).thenReturn(now);
            return page("/about", null);
        }
    }

    private String page(String address, String role) throws Exception {
        var request = get(address);
        // The error pages of the test need a signed-in user.
        if (role != null) request.with(user("x").roles(role));
        return mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse()
            .getContentAsString(StandardCharsets.UTF_8);
    }
}
