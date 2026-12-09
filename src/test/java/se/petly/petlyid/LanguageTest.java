package se.petly.petlyid;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetRepository;
import se.petly.petlyid.pet.Species;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

/**
 * Swedish is the main language, English the option: SV | EN in the menu (?lang=sv / ?lang=en),
 * remembered in a cookie, and on the account for logged-in users.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class LanguageTest {

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PetRepository pets;

    @BeforeEach
    void setUp() {
        AppUser anna = users.save(new AppUser("anna@test.se", "{noop}secret-password", Role.OWNER));
        Pet bella = new Pet("BELLA234");
        bella.setPetName("Bella");
        bella.setSpecies(Species.DOG);
        bella.setOwner(anna);
        pets.save(bella);
    }

    @Test
    void swedishByDefaultEvenForAnEnglishBrowser() throws Exception {
        mvc.perform(get("/").header("Accept-Language", "en-US,en"))
                .andExpect(content().string(allOf(
                        containsString("<html lang=\"sv\""),
                        containsString("Hjälp bortsprungna djur hem"),
                        not(containsString("Help lost pets get home")))));
    }

    @Test
    void tagPageIsInSwedish() throws Exception {
        mvc.perform(get("/t/BELLA234"))
                .andExpect(content().string(allOf(
                        containsString("Hej! Du hittade mig"),
                        containsString("Hund"))));
    }

    @Test
    void switchToEnglishIsRememberedInACookie() throws Exception {
        mvc.perform(get("/t/BELLA234").param("lang", "en"))
                .andExpect(cookie().value("lang", "en"))
                .andExpect(content().string(allOf(
                        containsString("<html lang=\"en\""),
                        containsString("Hi! You found me"),
                        containsString("Dog"))));

        mvc.perform(get("/t/BELLA234").cookie(new Cookie("lang", "en")))
                .andExpect(content().string(containsString("Hi! You found me")));
    }

    @Test
    void switchBackToSwedish() throws Exception {
        mvc.perform(get("/").cookie(new Cookie("lang", "en")).param("lang", "sv"))
                .andExpect(cookie().value("lang", "sv"))
                .andExpect(content().string(containsString("Hjälp bortsprungna djur hem")));
    }

    @Test
    void unknownLanguageMeansSwedish() throws Exception {
        mvc.perform(get("/").param("lang", "de"))
                .andExpect(content().string(allOf(
                        containsString("<html lang=\"sv\""),
                        containsString("Hjälp bortsprungna djur hem"))));
        mvc.perform(get("/").cookie(new Cookie("lang", "xx")))
                .andExpect(content().string(containsString("Hjälp bortsprungna djur hem")));
    }

    @Test
    void menuLinksKeepTheRestOfTheAddress() throws Exception {
        mvc.perform(get("/admin/tags/BELLA234/retire?version=0").with(user("admin@test.se").roles("ADMIN")))
                .andExpect(content().string(allOf(
                        containsString("href=\"/admin/tags/BELLA234/retire?version=0&amp;lang=sv\""),
                        containsString("href=\"/admin/tags/BELLA234/retire?version=0&amp;lang=en\""))));
    }

    @Test
    @WithMockUser(username = "anna@test.se", roles = "OWNER")
    void loggedInChoiceIsSavedOnTheAccount() throws Exception {
        mvc.perform(get("/my/pets").param("lang", "en"))
                .andExpect(content().string(containsString("My pets")));

        assertThat(users.findByEmailIgnoreCase("anna@test.se").orElseThrow().getLanguage()).isEqualTo("en");
    }

    @Test
    void loginSwitchesToTheLanguageSavedOnTheAccount() throws Exception {
        users.updateLanguage("anna@test.se", "en");

        mvc.perform(formLogin("/login").user("anna@test.se").password("secret-password"))
                .andExpect(redirectedUrl("/my/pets"))
                .andExpect(cookie().value("lang", "en"));
    }

    @Test
    void choiceMadeBeforeLoginIsSavedWhenTheAccountHasNone() throws Exception {
        mvc.perform(post("/login").with(csrf()).cookie(new Cookie("lang", "en"))
                        .param("username", "anna@test.se").param("password", "secret-password"))
                .andExpect(redirectedUrl("/my/pets"));

        assertThat(users.findByEmailIgnoreCase("anna@test.se").orElseThrow().getLanguage()).isEqualTo("en");
    }

    @Test
    void formErrorsFollowTheLanguage() throws Exception {
        mvc.perform(get("/my/pets/add").with(anna()).param("code", "NOPE2345").param("scanned", "1"))
                .andExpect(content().string(containsString("Vi hittade ingen bricka med den koden")));
        mvc.perform(get("/my/pets/add").with(anna()).param("code", "NOPE2345").param("scanned", "1").cookie(new Cookie("lang", "en")))
                .andExpect(content().string(containsString("find a tag with that code")));
    }

    @Test
    void swedishAndEnglishHaveTheSameTexts() throws IOException {
        Properties swedish = load("messages.properties");
        Properties english = load("messages_en.properties");
        assertThat(english.stringPropertyNames()).isEqualTo(swedish.stringPropertyNames());
        swedish.forEach((key, text) -> assertThat((String) text).as(key.toString()).isNotBlank());
    }

    private static RequestPostProcessor anna() {
        return user("anna@test.se").roles("OWNER");
    }

    private static Properties load(String name) throws IOException {
        Properties properties = new Properties();
        try (InputStream in = new ClassPathResource(name).getInputStream()) {
            properties.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        return properties;
    }
}
