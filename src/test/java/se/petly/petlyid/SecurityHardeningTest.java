package se.petly.petlyid;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetRepository;
import se.petly.petlyid.security.LoginAttemptRepository;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Security review: max lengths on every input, and one signed-in session per account.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SecurityHardeningTest {

    private static final String PASSWORD = "secret-password";

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PetRepository pets;
    @Autowired LoginAttemptRepository attempts;
    @Autowired EntityManager em;

    @BeforeEach
    void setUp() {
        AppUser anna = users.save(new AppUser("anna@test.se", "{noop}" + PASSWORD, Role.OWNER));
        users.save(new AppUser("boss@test.se", "{noop}" + PASSWORD, Role.ADMIN));
        Pet bella = new Pet("BELLA234");
        bella.setPetName("Bella");
        bella.setOwner(anna);
        pets.save(bella);
        em.flush();
    }

    // ---------- max lengths: the forms ----------

    @Test
    void loginAndRegisterFormsLimitTheLength() throws Exception {
        mvc.perform(get("/login"))
                .andExpect(content().string(allOf(
                        containsString("name=\"username\" type=\"text\" required maxlength=\"255\""),
                        containsString("type=\"password\" required maxlength=\"100\""))));
        mvc.perform(get("/register"))
                .andExpect(content().string(allOf(
                        containsString("maxlength=\"255\""),
                        containsString("minlength=\"10\" maxlength=\"64\""))));
    }

    @Test
    @WithMockUser(username = "anna@test.se", roles = "OWNER")
    void editPetFormLimitsEveryTextField() throws Exception {
        mvc.perform(get("/pets/BELLA234/edit"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("maxlength=\"100\" id=\"petName\""),
                        containsString("maxlength=\"100\" id=\"breed\""),
                        containsString("<textarea rows=\"4\" maxlength=\"2000\""),
                        containsString("maxlength=\"100\" id=\"contactName\""),
                        containsString("maxlength=\"50\" id=\"contactPhone\""),
                        containsString("maxlength=\"255\" id=\"contactEmail\""))));
    }

    // ---------- max lengths: the server (someone can skip the form) ----------

    @Test
    @WithMockUser(username = "anna@test.se", roles = "OWNER")
    void tooLongPetFieldsAreRefusedWithAMessage() throws Exception {
        mvc.perform(post("/pets/BELLA234/edit").with(csrf()).param("version", "0")
                        .param("petName", "B".repeat(101))
                        .param("breed", "x".repeat(101))
                        .param("contactPhone", "1".repeat(51))
                        .param("description", "d".repeat(2001)))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("För långt, högst 100 tecken"),
                        containsString("För långt, högst 50 tecken"),
                        containsString("För långt, högst 2000 tecken"))));
        em.flush();
        em.clear();
        assertThat(pets.findById("BELLA234").orElseThrow().getPetName()).isEqualTo("Bella");
    }

    @Test
    @WithMockUser(username = "anna@test.se", roles = "OWNER")
    void lineBreaksCountAsOneCharacterLikeInTheBrowser() throws Exception {
        // 1000 lines of one letter: 1999 characters in the browser, 2998 if \r\n counted as 2
        String text = String.join("\r\n", java.util.Collections.nCopies(1000, "a"));
        mvc.perform(post("/pets/BELLA234/edit").param("contactPhone", "070-123 45 67").with(csrf()).param("version", "0")
                        .param("petName", "Bella").param("description", text))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void registerRefusesAPasswordOver64Characters() throws Exception {
        String longPassword = "p".repeat(65);
        mvc.perform(post("/register").with(csrf())
                        .param("email", "new@test.se")
                        .param("password", longPassword).param("confirmPassword", longPassword))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Lösenordet måste vara 10–64 tecken")));
        assertThat(users.existsByEmailIgnoreCase("new@test.se")).isFalse();
    }

    @Test
    void registerRefusesAPasswordTooLongForBcryptInsteadOfCrashing() throws Exception {
        // 40 characters but 80 bytes: bcrypt only takes 72 and used to throw an error page
        String longPassword = "å".repeat(40);
        mvc.perform(post("/register").with(csrf())
                        .param("email", "new@test.se")
                        .param("password", longPassword).param("confirmPassword", longPassword))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Lösenordet är för långt")));
        assertThat(users.existsByEmailIgnoreCase("new@test.se")).isFalse();
    }

    @Test
    void registerRefusesAnEmailOver255Characters() throws Exception {
        String email = "a".repeat(250) + "@test.se";
        mvc.perform(post("/register").with(csrf())
                        .param("email", email)
                        .param("password", PASSWORD).param("confirmPassword", PASSWORD))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("För långt, högst 255 tecken")));
    }

    @Test
    void aHugeLoginNameIsRefusedWithoutAnErrorPage() throws Exception {
        long before = attempts.count();
        mvc.perform(formLogin("/login").user("a".repeat(300) + "@test.se").password(PASSWORD))
                .andExpect(redirectedUrl("/login?error"));
        assertThat(attempts.count()).isEqualTo(before); // nothing written to the database
    }

    @Test
    @WithMockUser(username = "anna@test.se", roles = "OWNER")
    void aHugeTagCodeIsJustNotFound() throws Exception {
        mvc.perform(get("/my/pets/add").param("code", "X".repeat(5000)).param("scanned", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"" + "X".repeat(32) + "\"")));
    }

    // ---------- one signed-in session per account ----------

    private MockHttpSession logIn(String email) throws Exception {
        return (MockHttpSession) mvc.perform(formLogin("/login").user(email).password(PASSWORD))
                .andExpect(authenticated())
                .andReturn().getRequest().getSession(false);
    }

    @Test
    void loggingInAgainSignsOutTheFirstSession() throws Exception {
        MockHttpSession phone = logIn("anna@test.se");
        mvc.perform(get("/my/pets").session(phone)).andExpect(status().isOk());

        MockHttpSession laptop = logIn("anna@test.se");

        mvc.perform(get("/my/pets").session(phone))
                .andExpect(redirectedUrl("/login?signedOut"));
        mvc.perform(get("/my/pets").session(laptop)).andExpect(status().isOk());
        mvc.perform(get("/login?signedOut"))
                .andExpect(content().string(containsString("Du har loggats ut")));
    }

    @Test
    void anotherAccountLoggingInDoesNotSignYouOut() throws Exception {
        MockHttpSession anna = logIn("anna@test.se");
        logIn("boss@test.se");
        mvc.perform(get("/my/pets").session(anna)).andExpect(status().isOk());
    }

    @Test
    void removingAnAdminRoleSignsThemOutAtOnce() throws Exception {
        AppUser second = users.save(new AppUser("second@test.se", "{noop}" + PASSWORD, Role.ADMIN));
        em.flush();
        MockHttpSession secondAdmin = logIn("second@test.se");
        mvc.perform(get("/admin").session(secondAdmin)).andExpect(status().isOk());

        MockHttpSession boss = logIn("boss@test.se");
        mvc.perform(post("/admin/users/" + second.getPublicId() + "/role").session(boss).with(csrf())
                        .param("role", "OWNER").param("version", "0"))
                .andExpect(status().is3xxRedirection());

        // Before, the old ADMIN role stayed in their session until they logged out
        mvc.perform(get("/admin").session(secondAdmin))
                .andExpect(redirectedUrl("/login?signedOut"));
    }

    @Test
    void resettingAPasswordSignsTheUserOut() throws Exception {
        MockHttpSession anna = logIn("anna@test.se");
        MockHttpSession boss = logIn("boss@test.se");
        UUID annaId = users.findByEmailIgnoreCase("anna@test.se").orElseThrow().getPublicId();

        mvc.perform(post("/admin/users/" + annaId + "/reset-password").session(boss).with(csrf())
                        .param("version", "0"))
                .andExpect(status().is3xxRedirection());

        mvc.perform(get("/my/pets").session(anna))
                .andExpect(redirectedUrl("/login?signedOut"));
    }
}
