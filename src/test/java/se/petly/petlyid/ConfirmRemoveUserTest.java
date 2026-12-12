package se.petly.petlyid;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetRepository;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Remove user first opens a confirm page (no browser pop-up) that names the user and the
 * tags that will be unlinked. Nothing changes until Confirm, and the version check still
 * works through it.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ConfirmRemoveUserTest {

    private static final String STALE = "Någon annan har ändrat det här";

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PetRepository pets;
    @Autowired EntityManager em;

    UUID annaId;
    UUID bertilId;
    UUID adminId;

    @BeforeEach
    void setUp() {
        AppUser anna = users.save(new AppUser("anna@test.se", "{noop}secret-password", Role.OWNER));
        AppUser bertil = users.save(new AppUser("bertil@test.se", "{noop}secret-password", Role.OWNER));
        AppUser admin = users.save(new AppUser("admin@test.se", "{noop}secret-password", Role.ADMIN));
        annaId = anna.getPublicId();
        bertilId = bertil.getPublicId();
        adminId = admin.getPublicId();

        Pet bella = new Pet("BELLA234");
        bella.setPetName("Bella");
        bella.setOwner(anna);
        pets.save(bella);
        Pet rex = new Pet("REXX2345");
        rex.setPetName("Rex");
        rex.setOwner(anna);
        pets.save(rex);
        commit();
    }

    /** Ends the "request" like a real commit would: writes changes and raises versions. */
    private void commit() {
        em.flush();
        em.clear();
    }

    private AppUser anna() {
        return users.findByPublicId(annaId).orElseThrow();
    }

    // ---------- admin page ----------

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void usersPageLinksToConfirmPageWithoutBrowserPopup() throws Exception {
        mvc.perform(get("/admin/users"))
                .andExpect(content().string(allOf(
                        containsString("/admin/users/" + annaId + "/disable?version=0"),
                        not(containsString("/admin/users/" + adminId + "/disable")),
                        not(containsString("confirm(")))));
    }

    /** Admin links use the random public id, never the row number that counts up. */
    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void usersPageNeverShowsTheRowNumber() throws Exception {
        Long rowId = anna().getId();
        mvc.perform(get("/admin/users"))
                .andExpect(content().string(not(containsString("/admin/users/" + rowId + "/"))));
        mvc.perform(get("/admin/users/" + rowId + "/disable").param("version", "0"))
                .andExpect(status().is4xxClientError());
    }

    // ---------- confirm page ----------

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void confirmPageNamesUserAndTheirTagsAndChangesNothing() throws Exception {
        mvc.perform(get("/admin/users/" + annaId + "/disable").param("version", "0"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("Ta bort anna@test.se?"),
                        containsString("Ägare"),
                        containsString("kan inte logga in längre"),
                        containsString("De här 2 brickorna kopplas bort"),
                        containsString("BELLA234"),
                        containsString("Bella"),
                        containsString("REXX2345"),
                        containsString("Rex"),
                        containsString("action=\"/admin/users/" + annaId + "/disable\""),
                        containsString("name=\"version\" value=\"0\""),
                        containsString("Bekräfta borttagning"),
                        containsString("Avbryt"))));
        commit();

        assertThat(anna().isEnabled()).isTrue();
        assertThat(anna().getVersion()).isZero();
        assertThat(pets.findById("BELLA234").orElseThrow().getOwner()).isNotNull();
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void confirmPageForUserWithoutTagsSaysSo() throws Exception {
        mvc.perform(get("/admin/users/" + bertilId + "/disable").param("version", "0"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("Ta bort bertil@test.se?"),
                        containsString("Personen har inga brickor."),
                        not(containsString("kopplas bort från personen")))));
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void confirmingAfterTheConfirmPageRemovesTheUser() throws Exception {
        mvc.perform(get("/admin/users/" + annaId + "/disable").param("version", "0"))
                .andExpect(status().isOk());
        mvc.perform(post("/admin/users/" + annaId + "/disable").with(csrf()).param("version", "0"))
                .andExpect(redirectedUrl("/admin/users"))
                .andExpect(flash().attribute("message", containsString("Användaren är borttagen")));
        commit();

        assertThat(anna().isEnabled()).isFalse();
        assertThat(pets.findById("BELLA234").orElseThrow().getOwner()).isNull();
        assertThat(pets.findById("REXX2345").orElseThrow().getOwner()).isNull();
    }

    // ---------- version check through the confirm step ----------

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void changeWhileConfirmPageIsOpenIsRefusedOnConfirm() throws Exception {
        mvc.perform(get("/admin/users/" + annaId + "/disable").param("version", "0"))
                .andExpect(status().isOk());

        // Another admin changes her role while the confirm page is open
        mvc.perform(post("/admin/users/" + annaId + "/role").with(csrf())
                .param("role", "ADMIN").param("version", "0"));
        commit();

        mvc.perform(post("/admin/users/" + annaId + "/disable").with(csrf()).param("version", "0"))
                .andExpect(flash().attribute("error", containsString(STALE)));
        commit();

        assertThat(anna().isEnabled()).isTrue();
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void changeBeforeConfirmPageOpensIsCaughtStraightAway() throws Exception {
        mvc.perform(post("/admin/users/" + annaId + "/role").with(csrf())
                .param("role", "ADMIN").param("version", "0"));
        commit();

        mvc.perform(get("/admin/users/" + annaId + "/disable").param("version", "0"))
                .andExpect(redirectedUrl("/admin/users"))
                .andExpect(flash().attribute("error", containsString(STALE)));
    }

    // ---------- nothing to confirm ----------

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void confirmForYourselfGoesBack() throws Exception {
        mvc.perform(get("/admin/users/" + adminId + "/disable").param("version", "0"))
                .andExpect(redirectedUrl("/admin/users"))
                .andExpect(flash().attribute("error", containsString("kan inte ta bort dig själv")));
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void confirmForAlreadyRemovedUserGoesBack() throws Exception {
        anna().disable();
        commit();

        mvc.perform(get("/admin/users/" + annaId + "/disable").param("version", "1"))
                .andExpect(redirectedUrl("/admin/users"))
                .andExpect(flash().attribute("error", containsString("redan borttagen")));
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void confirmForUnknownUserIs404() throws Exception {
        mvc.perform(get("/admin/users/" + UUID.randomUUID() + "/disable").param("version", "0"))
                .andExpect(status().isNotFound());
    }

    // ---------- access ----------

    @Test
    @WithMockUser(username = "anna@test.se", roles = "OWNER")
    void ownersCannotOpenConfirmPage() throws Exception {
        mvc.perform(get("/admin/users/" + bertilId + "/disable").param("version", "0"))
                .andExpect(status().isForbidden());
    }
}
