package se.petly.petlyid;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetPhoto;
import se.petly.petlyid.pet.PetPhotoRepository;
import se.petly.petlyid.pet.PetRepository;
import se.petly.petlyid.pet.PetStatus;
import se.petly.petlyid.pet.PictureBackground;
import se.petly.petlyid.pet.Species;
import se.petly.petlyid.security.LoginAttempt;
import se.petly.petlyid.security.LoginAttemptRepository;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * An owner deletes their own account from the Profile page. Unlike admin Remove user, this
 * really erases their data (GDPR): the account row, login attempts, and on every tag the
 * photo and all pet and contact details. The tags stay usable, so they can be activated again.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AccountDeletionTest {

    private static final String PASSWORD = "anna-password-123";

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PetRepository pets;
    @Autowired PetPhotoRepository photos;
    @Autowired LoginAttemptRepository loginAttempts;
    @Autowired PasswordEncoder encoder;
    @Autowired EntityManager em;

    Long annaId;

    @BeforeEach
    void setUp() {
        AppUser anna = users.save(new AppUser("anna@test.se", encoder.encode(PASSWORD), Role.OWNER));
        AppUser bertil = users.save(new AppUser("bertil@test.se", encoder.encode(PASSWORD), Role.OWNER));
        users.save(new AppUser("admin@test.se", encoder.encode(PASSWORD), Role.ADMIN));
        annaId = anna.getId();

        Pet bella = new Pet("BELLA234");
        bella.setOwner(anna);
        bella.setPetName("Bella");
        bella.setSpecies(Species.DOG);
        bella.setBreed("Labrador");
        bella.setDescription("Friendly, lives on Storgatan 1");
        bella.setBackground(PictureBackground.PLUM);
        bella.setContactName("Anna");
        bella.setContactPhone("070-123 45 67");
        bella.setContactEmail("anna@test.se");
        bella.setShowContactEmail(true);
        bella.setShowContactName(false);
        pets.save(bella);
        PetPhoto photo = new PetPhoto("BELLA234");
        photo.replace(new byte[] {1, 2, 3});
        photos.save(photo);

        Pet rex = new Pet("REXX2345");
        rex.setOwner(bertil);
        rex.setPetName("Rex");
        pets.save(rex);

        loginAttempts.save(new LoginAttempt("anna@test.se", Instant.now()));
        loginAttempts.save(new LoginAttempt("bertil@test.se", Instant.now()));
        commit();
    }

    private void commit() {
        em.flush();
        em.clear();
    }

    // ---------- Profile and confirm page ----------

    @Test
    @WithMockUser(username = "anna@test.se", roles = "OWNER")
    void profileLinksToDeleteAndPrivacy() throws Exception {
        mvc.perform(get("/my/profile"))
                .andExpect(content().string(allOf(
                        containsString("href=\"/my/delete\""),
                        containsString("href=\"/privacy\""))));
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void adminProfileHasNoDeleteButton() throws Exception {
        mvc.perform(get("/my/profile"))
                .andExpect(content().string(allOf(
                        not(containsString("href=\"/my/delete\"")),
                        containsString("Administratörer kan inte radera sitt eget konto"))));
    }

    @Test
    @WithMockUser(username = "anna@test.se", roles = "OWNER")
    void confirmPageNamesTagsAndChangesNothing() throws Exception {
        mvc.perform(get("/my/delete"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("Radera ditt konto?"),
                        containsString("Den här brickan nollställs"),
                        not(containsString("BELLA234")),
                        containsString("Bella"),
                        not(containsString("REXX2345")),
                        containsString("Det går inte att ångra"),
                        containsString("name=\"password\""),
                        containsString(">Radera konto</button>"))));
        commit();

        assertThat(users.findById(annaId)).isPresent();
        assertThat(pets.findById("BELLA234").orElseThrow().getOwner()).isNotNull();
    }

    // ---------- deleting ----------

    @Test
    @WithMockUser(username = "anna@test.se", roles = "OWNER")
    void deletingErasesAccountAndPetDataButKeepsTheTag() throws Exception {
        mvc.perform(post("/my/delete").with(csrf()).param("password", PASSWORD))
                .andExpect(redirectedUrl("/?deleted"));
        commit();

        assertThat(users.findById(annaId)).isEmpty();
        assertThat(users.findByEmailIgnoreCase("anna@test.se")).isEmpty();
        assertThat(loginAttempts.countByEmailAndAttemptedAtAfter("anna@test.se", Instant.EPOCH)).isZero();
        assertThat(photos.existsById("BELLA234")).isFalse();

        Pet bella = pets.findById("BELLA234").orElseThrow();
        assertThat(bella.getStatus()).isEqualTo(PetStatus.ACTIVE);
        assertThat(bella.getOwner()).isNull();
        assertThat(bella.getPetName()).isNull();
        assertThat(bella.getSpecies()).isNull();
        assertThat(bella.getBreed()).isNull();
        assertThat(bella.getDescription()).isNull();
        assertThat(bella.getContactName()).isNull();
        assertThat(bella.getContactPhone()).isNull();
        assertThat(bella.getContactEmail()).isNull();
        assertThat(bella.getBackground()).isEqualTo(PictureBackground.PINK);
        assertThat(bella.isShowContactEmail()).isFalse();
        assertThat(bella.isShowContactName()).isTrue();

        // Other people are untouched
        assertThat(users.findByEmailIgnoreCase("bertil@test.se")).isPresent();
        assertThat(pets.findById("REXX2345").orElseThrow().getPetName()).isEqualTo("Rex");
        assertThat(loginAttempts.countByEmailAndAttemptedAtAfter("bertil@test.se", Instant.EPOCH)).isOne();
    }

    @Test
    void afterDeletingTheTagCanBeActivatedAgainAndShowsNothingOld() throws Exception {
        mvc.perform(post("/my/delete").with(csrf()).with(user("anna@test.se").roles("OWNER"))
                        .param("password", PASSWORD))
                .andExpect(redirectedUrl("/?deleted"));
        commit();

        mvc.perform(get("/t/BELLA234"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        not(containsString("Bella")),
                        not(containsString("070-123")))));

        mvc.perform(post("/my/claim/BELLA234").with(csrf()).with(user("bertil@test.se").roles("OWNER"))
                .param("petName", "Pixel"));
        commit();
        Pet tag = pets.findById("BELLA234").orElseThrow();
        assertThat(tag.getOwner().getEmail()).isEqualTo("bertil@test.se");
        assertThat(tag.getPetName()).isEqualTo("Pixel");
        assertThat(tag.getContactPhone()).isNull();
    }

    @Test
    @WithMockUser(username = "anna@test.se", roles = "OWNER")
    void wrongPasswordDeletesNothing() throws Exception {
        mvc.perform(post("/my/delete").with(csrf()).param("password", "not-my-password"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Det är inte ditt lösenord")));
        commit();

        assertThat(users.findById(annaId)).isPresent();
        assertThat(pets.findById("BELLA234").orElseThrow().getPetName()).isEqualTo("Bella");
        assertThat(photos.existsById("BELLA234")).isTrue();
    }

    @Test
    void withoutCsrfTokenNothingIsDeleted() throws Exception {
        mvc.perform(post("/my/delete").with(user("anna@test.se").roles("OWNER")).param("password", PASSWORD))
                .andExpect(status().isForbidden());
        commit();

        assertThat(users.findById(annaId)).isPresent();
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void adminsCantDeleteThemselves() throws Exception {
        mvc.perform(get("/my/delete"))
                .andExpect(redirectedUrl("/my/profile"))
                .andExpect(flash().attribute("error", containsString("Administratörer kan inte radera")));
        mvc.perform(post("/my/delete").with(csrf()).param("password", PASSWORD))
                .andExpect(redirectedUrl("/my/profile"));
        commit();

        assertThat(users.findByEmailIgnoreCase("admin@test.se")).isPresent();
    }

    @Test
    void visitorIsSentToLogin() throws Exception {
        mvc.perform(get("/my/delete"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    void startPageSaysTheAccountIsDeleted() throws Exception {
        mvc.perform(get("/").param("deleted", ""))
                .andExpect(content().string(containsString("Ditt konto är raderat.")));
    }

    // ---------- privacy page ----------

    @Test
    void privacyPageIsOpenToEveryone() throws Exception {
        mvc.perform(get("/privacy"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("Vilka uppgifter sparar vi?"),
                        containsString("Frankfurt"),
                        containsString("petlyid.github.io"),
                        containsString("7 dagar"),
                        containsString("imy.se"),
                        // no PRIVACY_EMAIL in tests: falls back to the contact address
                        containsString("mailto:petly.id.uf@outlook.com"))));
    }

    @Test
    void startAndRegisterPagesLinkToPrivacy() throws Exception {
        mvc.perform(get("/")).andExpect(content().string(containsString("href=\"/privacy\"")));
        mvc.perform(get("/register")).andExpect(content().string(containsString("href=\"/privacy\"")));
    }
}
