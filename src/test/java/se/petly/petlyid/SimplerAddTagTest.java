package se.petly.petlyid;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetRepository;
import se.petly.petlyid.pet.Species;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * Adding a new tag in as few steps as possible:
 *  - in the app: + opens the camera at once, and after the scan one page asks for the pet's
 *    name and activates the tag (no separate "Activate tag X?" page);
 *  - from a scanned tag: "Create an account and activate", and the new account is logged in
 *    at once and taken to that same page (no second trip to the login page).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SimplerAddTagTest {

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PetRepository pets;
    @Autowired SessionRegistry sessionRegistry;

    @BeforeEach
    void setUp() {
        users.save(new AppUser("anna@test.se", "{noop}secret-password", Role.OWNER));
        AppUser bob = users.save(new AppUser("bob@test.se", "{noop}secret-password", Role.OWNER));
        users.save(new AppUser("admin@test.se", "{noop}secret-password", Role.ADMIN));
        pets.save(new Pet("FREE2345"));
        Pet taken = new Pet("REX23456");
        taken.setOwner(bob);
        taken.setPetName("Rex");
        pets.save(taken);
    }

    // ---------- in the app ----------

    @Test
    void cameraOpensByItselfForOwnersButNotForAdmins() throws Exception {
        mvc.perform(get("/my/pets/add").with(user("anna@test.se").roles("OWNER")))
                .andExpect(content().string(containsString("data-autostart=\"true\"")));
        mvc.perform(get("/my/pets/add").with(user("admin@test.se").roles("ADMIN")))
                .andExpect(content().string(containsString("data-autostart=\"false\"")));
    }

    @Test
    void activatePageAsksForTheName() throws Exception {
        mvc.perform(get("/my/claim/FREE2345").with(user("anna@test.se").roles("OWNER")))
                .andExpect(status().isOk())
                .andExpect(view().name("claim"))
                .andExpect(content().string(allOf(
                        containsString("Vad heter ditt djur?"),
                        containsString("name=\"petName\""),
                        containsString("name=\"species\""),
                        containsString("Aktivera brickan"))));
    }

    @Test
    void nameAndActivateInOneStep() throws Exception {
        mvc.perform(post("/my/claim/FREE2345").with(csrf()).with(user("anna@test.se").roles("OWNER"))
                        .param("petName", "  Bella ").param("species", "DOG"))
                .andExpect(redirectedUrl("/my/added/FREE2345"));
        Pet pet = pets.findById("FREE2345").orElseThrow();
        assertThat(pet.getOwner().getEmail()).isEqualTo("anna@test.se");
        assertThat(pet.getPetName()).isEqualTo("Bella");
        assertThat(pet.getSpecies()).isEqualTo(Species.DOG);
    }

    @Test
    void withoutANameNothingIsActivated() throws Exception {
        mvc.perform(post("/my/claim/FREE2345").with(csrf()).with(user("anna@test.se").roles("OWNER"))
                        .param("petName", " "))
                .andExpect(status().isOk())
                .andExpect(view().name("claim"));
        assertThat(pets.findById("FREE2345").orElseThrow().getOwner()).isNull();
    }

    @Test
    void pressingActivateAgainDoesNotRenameThePet() throws Exception {
        mvc.perform(post("/my/claim/FREE2345").with(csrf()).with(user("anna@test.se").roles("OWNER"))
                .param("petName", "Bella"));
        mvc.perform(post("/my/claim/FREE2345").with(csrf()).with(user("anna@test.se").roles("OWNER"))
                        .param("petName", "Other"))
                .andExpect(redirectedUrl("/my/added/FREE2345"));
        assertThat(pets.findById("FREE2345").orElseThrow().getPetName()).isEqualTo("Bella");
    }

    @Test
    void someoneElsesTagIsNotRenamed() throws Exception {
        mvc.perform(post("/my/claim/REX23456").with(csrf()).with(user("anna@test.se").roles("OWNER"))
                        .param("petName", "Mine"))
                .andExpect(status().isConflict());
        Pet pet = pets.findById("REX23456").orElseThrow();
        assertThat(pet.getPetName()).isEqualTo("Rex");
        assertThat(pet.getOwner().getEmail()).isEqualTo("bob@test.se");
    }

    // ---------- from a scanned tag ----------

    @Test
    void newTagPageHasOneButtonToSetItUp() throws Exception {
        mvc.perform(get("/t/FREE2345"))
                .andExpect(content().string(allOf(
                        containsString("href=\"/t/FREE2345/setup\""),
                        containsString("Aktivera brickan"),
                        not(containsString("/register")))));
    }

    @Test
    void setupPageOffersCreateAccountFirstAndLogInSecond() throws Exception {
        String page = mvc.perform(get("/t/FREE2345/setup"))
                .andExpect(status().isOk())
                .andExpect(view().name("tag-setup"))
                .andExpect(content().string(allOf(
                        containsString("<a class=\"button block big\" href=\"/register?tag=FREE2345\">Skapa ett konto</a>"),
                        containsString("<a class=\"button secondary block\" href=\"/my/claim/FREE2345\">Logga in</a>"))))
                .andReturn().getResponse().getContentAsString();
        assertThat(page.indexOf("href=\"/register?tag=FREE2345\"")).isLessThan(page.indexOf("href=\"/my/claim/FREE2345\""));
    }

    @Test
    void loggedInOwnersSkipTheSetupPage() throws Exception {
        mvc.perform(get("/t/FREE2345/setup").with(user("anna@test.se").roles("OWNER")))
                .andExpect(redirectedUrl("/my/claim/FREE2345"));
    }

    @Test
    void setupOfATakenTagGoesBackToItsPage() throws Exception {
        mvc.perform(get("/t/REX23456/setup")).andExpect(redirectedUrl("/t/REX23456"));
    }

    @Test
    void registeringLogsInAndGoesOnToTheTag() throws Exception {
        MvcResult result = mvc.perform(post("/register").with(csrf())
                        .param("email", "New@test.se")
                        .param("password", "a-good-password")
                        .param("confirmPassword", "a-good-password")
                        .param("tag", "free2345"))
                .andExpect(redirectedUrl("/my/claim/FREE2345"))
                .andReturn();
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);

        // Logged in: the activate page opens without the login page
        mvc.perform(get("/my/claim/FREE2345").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("claim"));
        // ... as an owner, never more
        assertThat(users.findByEmailIgnoreCase("new@test.se").orElseThrow().getRole()).isEqualTo(Role.OWNER);
        // ... and counted for "one session per account", like a normal login
        assertThat(sessionRegistry.getAllPrincipals())
                .anyMatch(p -> p instanceof UserDetails u && u.getUsername().equals("new@test.se"));
    }

    @Test
    void registerPageMentionsTheTag() throws Exception {
        mvc.perform(get("/register").param("tag", "FREE2345"))
                .andExpect(content().string(allOf(
                        containsString("aktivera din nya bricka"),
                        containsString("name=\"tag\" value=\"FREE2345\""))));
    }

    @Test
    void tagFieldCantSendAnyoneElsewhere() throws Exception {
        for (String tag : new String[] {"https://evil.example", "//evil.example", "../admin", "ABC"}) {
            mvc.perform(post("/register").with(csrf())
                            .param("email", "x" + tag.length() + "@test.se")
                            .param("password", "a-good-password")
                            .param("confirmPassword", "a-good-password")
                            .param("tag", tag))
                    .andExpect(redirectedUrl("/my/pets"));
        }
    }

    @Test
    void haveAnAccountLoginRemembersTheTag() throws Exception {
        MockHttpSession session = new MockHttpSession();
        mvc.perform(get("/my/claim/FREE2345").session(session))
                .andExpect(redirectedUrlPattern("**/login"));
        mvc.perform(get("/login").session(session))
                .andExpect(content().string(allOf(
                        containsString("Logga in för att aktivera din nya bricka."),
                        containsString("href=\"/register?tag=FREE2345\""))));
    }

    @Test
    void plainLoginPageHasNoTagNote() throws Exception {
        mvc.perform(get("/login"))
                .andExpect(content().string(allOf(
                        not(containsString("aktivera din nya bricka")),
                        containsString("href=\"/register\""))));
    }

    @Test
    void theTagCodeIsNotShownWhileSettingUp() throws Exception {
        MockHttpSession session = new MockHttpSession();
        mvc.perform(get("/my/claim/FREE2345").session(session));
        String login = mvc.perform(get("/login").session(session)).andReturn().getResponse().getContentAsString();
        String register = mvc.perform(get("/register").param("tag", "FREE2345")).andReturn().getResponse().getContentAsString();
        String claim = mvc.perform(get("/my/claim/FREE2345").with(user("anna@test.se").roles("OWNER")))
                .andReturn().getResponse().getContentAsString();
        // Only in links and the hidden field, never as text the owner reads
        for (String page : new String[] {login, register, claim}) {
            assertThat(page.replaceAll("(href|action|value)=\"[^\"]*\"", "")).doesNotContain("FREE2345");
        }
    }

    @Test
    void bigDoneScreenAfterActivating() throws Exception {
        mvc.perform(post("/my/claim/FREE2345").with(csrf()).with(user("anna@test.se").roles("OWNER"))
                .param("petName", "Bella"));
        mvc.perform(get("/my/added/FREE2345").with(user("anna@test.se").roles("OWNER")))
                .andExpect(status().isOk())
                .andExpect(view().name("success"))
                .andExpect(content().string(allOf(
                        containsString("Hurra, Bella är tillagd!"),
                        containsString("href=\"/pets/FREE2345/edit\">Lägg till uppgifter</a>"),
                        containsString("href=\"/my/pets\">Till startsidan</a>"))));
    }

    @Test
    void doneScreenIsOnlyForTheOwner() throws Exception {
        mvc.perform(get("/my/added/REX23456").with(user("anna@test.se").roles("OWNER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void savedMessagesAreGreenNotPink() throws Exception {
        mvc.perform(get("/pets/REX23456/edit").with(user("bob@test.se").roles("OWNER"))
                        .flashAttr("message", "Sparat ✓"))
                .andExpect(content().string(containsString("<p class=\"notice success\">Sparat ✓</p>")));
    }
}
