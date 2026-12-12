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
 * Unlink and Retire first open a confirm page (no browser pop-up) that names the tag
 * and pet. Nothing changes until Confirm, and the version check still works through it.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ConfirmTagActionsTest {

    private static final String STALE = "Någon annan har ändrat det här";

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PetRepository pets;
    @Autowired EntityManager em;

    @BeforeEach
    void setUp() {
        AppUser anna = users.save(new AppUser("anna@test.se", "{noop}secret-password", Role.OWNER));
        users.save(new AppUser("admin@test.se", "{noop}secret-password", Role.ADMIN));

        Pet bella = new Pet("BELLA234");
        bella.setPetName("Bella");
        bella.setOwner(anna);
        pets.save(bella);
        pets.save(new Pet("FREE2345"));
        commit();
    }

    /** Ends the "request" like a real commit would: writes changes and raises versions. */
    private void commit() {
        em.flush();
        em.clear();
    }

    private Pet bella() {
        return pets.findById("BELLA234").orElseThrow();
    }

    // ---------- admin page ----------

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void adminPageLinksToConfirmPagesWithoutBrowserPopups() throws Exception {
        mvc.perform(get("/admin"))
                .andExpect(content().string(allOf(
                        containsString("/admin/tags/BELLA234/release?version=0"),
                        containsString("/admin/tags/BELLA234/retire?version=0"),
                        not(containsString("confirm('Unlink")),
                        not(containsString("confirm('Retire")))));
    }

    // ---------- confirm pages ----------

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void unlinkConfirmPageNamesTagPetAndOwnerAndChangesNothing() throws Exception {
        mvc.perform(get("/admin/tags/BELLA234/release").param("version", "0"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("Koppla bort bricka BELLA234?"),
                        containsString("Bella"),
                        containsString("anna@test.se"),
                        containsString("kopplas bort från den här ägaren"),
                        containsString("action=\"/admin/tags/BELLA234/release\""),
                        containsString("name=\"version\" value=\"0\""),
                        containsString("Bekräfta bortkoppling"),
                        containsString("Avbryt"))));
        commit();

        assertThat(bella().getOwner()).isNotNull();
        assertThat(bella().getVersion()).isZero();
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void retireConfirmPageWarnsItCannotBeUndoneAndChangesNothing() throws Exception {
        mvc.perform(get("/admin/tags/BELLA234/retire").param("version", "0"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("Ta bricka BELLA234 ur bruk?"),
                        containsString("Bella"),
                        containsString("Det går inte att ångra"),
                        containsString("action=\"/admin/tags/BELLA234/retire\""),
                        containsString("name=\"version\" value=\"0\""),
                        containsString("Ja, ta ur bruk"))));
        commit();

        assertThat(bella().isRetired()).isFalse();
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void retireConfirmWorksForTagWithoutOwner() throws Exception {
        mvc.perform(get("/admin/tags/FREE2345/retire").param("version", "0"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Inte aktiverad")));
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void confirmingAfterTheConfirmPageDoesTheAction() throws Exception {
        mvc.perform(get("/admin/tags/BELLA234/release").param("version", "0"))
                .andExpect(status().isOk());
        mvc.perform(post("/admin/tags/BELLA234/release").with(csrf()).param("version", "0"))
                .andExpect(redirectedUrl("/admin"))
                .andExpect(flash().attribute("message", containsString("inte längre kopplad")));
        commit();

        assertThat(bella().getOwner()).isNull();
    }

    // ---------- version check through the confirm step ----------

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void changeWhileConfirmPageIsOpenIsRefusedOnConfirm() throws Exception {
        mvc.perform(get("/admin/tags/BELLA234/retire").param("version", "0"))
                .andExpect(status().isOk());

        // Someone edits the pet while the confirm page is open
        mvc.perform(post("/pets/BELLA234/edit").param("contactPhone", "070-123 45 67").with(csrf())
                .param("petName", "Changed").param("version", "0"));
        commit();

        mvc.perform(post("/admin/tags/BELLA234/retire").with(csrf()).param("version", "0"))
                .andExpect(flash().attribute("error", containsString(STALE)));
        commit();

        assertThat(bella().isRetired()).isFalse();
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void changeBeforeConfirmPageOpensIsCaughtStraightAway() throws Exception {
        mvc.perform(post("/pets/BELLA234/edit").param("contactPhone", "070-123 45 67").with(csrf())
                .param("petName", "Changed").param("version", "0"));
        commit();

        mvc.perform(get("/admin/tags/BELLA234/release").param("version", "0"))
                .andExpect(redirectedUrl("/admin"))
                .andExpect(flash().attribute("error", containsString(STALE)));
    }

    // ---------- nothing to confirm ----------

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void unlinkConfirmForTagWithoutOwnerGoesBack() throws Exception {
        mvc.perform(get("/admin/tags/FREE2345/release").param("version", "0"))
                .andExpect(redirectedUrl("/admin"))
                .andExpect(flash().attribute("error", containsString("är inte kopplad till någon ägare")));
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void confirmForRetiredTagGoesBack() throws Exception {
        bella().retire();
        commit();

        mvc.perform(get("/admin/tags/BELLA234/retire").param("version", "1"))
                .andExpect(redirectedUrl("/admin"))
                .andExpect(flash().attribute("error", containsString("redan tagen ur bruk")));
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void confirmForUnknownTagIs404() throws Exception {
        mvc.perform(get("/admin/tags/NOPE2345/retire").param("version", "0"))
                .andExpect(status().isNotFound());
    }

    // ---------- access ----------

    @Test
    @WithMockUser(username = "anna@test.se", roles = "OWNER")
    void ownersCannotOpenConfirmPages() throws Exception {
        mvc.perform(get("/admin/tags/BELLA234/release").param("version", "0"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/admin/tags/BELLA234/retire").param("version", "0"))
                .andExpect(status().isForbidden());
    }
}
