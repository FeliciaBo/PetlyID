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

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Two people working from the same page: the first save wins, the second one is told
 * "Någon annan har ändrat det här" and changes nothing.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class OptimisticLockingTest {

    private static final String STALE = "Någon annan har ändrat det här";

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PetRepository pets;
    @Autowired EntityManager em;

    UUID annaId;

    @BeforeEach
    void setUp() {
        AppUser anna = users.save(new AppUser("anna@test.se", "{noop}secret-password", Role.OWNER));
        users.save(new AppUser("admin@test.se", "{noop}secret-password", Role.ADMIN));
        annaId = anna.getPublicId();

        Pet bella = new Pet("BELLA234");
        bella.setPetName("Bella");
        bella.setOwner(anna);
        pets.save(bella);
        em.flush();
    }

    /** Ends the "request" like a real commit would: writes changes and raises versions. */
    private void commit() {
        em.flush();
        em.clear();
    }

    @Test
    @WithMockUser(username = "anna@test.se", roles = "OWNER")
    void secondPetEditWithOldVersionLoses() throws Exception {
        mvc.perform(post("/pets/BELLA234/edit").param("contactPhone", "070-123 45 67").with(csrf())
                        .param("petName", "First").param("version", "0"))
                .andExpect(status().is3xxRedirection());
        commit();

        mvc.perform(post("/pets/BELLA234/edit").param("contactPhone", "070-123 45 67").with(csrf())
                        .param("petName", "Second").param("version", "0"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(STALE)))
                .andExpect(content().string(containsString("Second"))); // their input is kept
        commit();

        assertThat(pets.findById("BELLA234").orElseThrow().getPetName()).isEqualTo("First");
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void secondRoleChangeWithOldVersionLoses() throws Exception {
        mvc.perform(post("/admin/users/" + annaId + "/role").with(csrf())
                        .param("role", "ADMIN").param("version", "0"))
                .andExpect(flash().attribute("message", containsString("Rollen är ändrad")));
        commit();

        mvc.perform(post("/admin/users/" + annaId + "/role").with(csrf())
                        .param("role", "OWNER").param("version", "0"))
                .andExpect(flash().attribute("error", containsString(STALE)));
        commit();

        assertThat(users.findByPublicId(annaId).orElseThrow().getRole()).isEqualTo(Role.ADMIN);
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void removingUserWithOldVersionIsRefused() throws Exception {
        mvc.perform(post("/admin/users/" + annaId + "/role").with(csrf())
                .param("role", "ADMIN").param("version", "0"));
        commit();

        mvc.perform(post("/admin/users/" + annaId + "/disable").with(csrf()).param("version", "0"))
                .andExpect(flash().attribute("error", containsString(STALE)));
        commit();

        assertThat(users.findByPublicId(annaId).orElseThrow().isEnabled()).isTrue();
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void retiringTagWithOldVersionIsRefused() throws Exception {
        mvc.perform(post("/pets/BELLA234/edit").param("contactPhone", "070-123 45 67").with(csrf())
                .param("petName", "Changed").param("version", "0"));
        commit();

        mvc.perform(post("/admin/tags/BELLA234/retire").with(csrf()).param("version", "0"))
                .andExpect(flash().attribute("error", containsString(STALE)));
        commit();

        assertThat(pets.findById("BELLA234").orElseThrow().isRetired()).isFalse();
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void retiringWithCurrentVersionWorks() throws Exception {
        mvc.perform(post("/admin/tags/BELLA234/retire").with(csrf()).param("version", "0"))
                .andExpect(flash().attribute("message", containsString("tagen ur bruk")));
        commit();

        assertThat(pets.findById("BELLA234").orElseThrow().isRetired()).isTrue();
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void unlinkingTagWithOldVersionIsRefused() throws Exception {
        mvc.perform(post("/pets/BELLA234/edit").param("contactPhone", "070-123 45 67").with(csrf())
                .param("petName", "Changed").param("version", "0"));
        commit();

        mvc.perform(post("/admin/tags/BELLA234/release").with(csrf()).param("version", "0"))
                .andExpect(flash().attribute("error", containsString(STALE)));
        commit();

        assertThat(pets.findById("BELLA234").orElseThrow().getOwner()).isNotNull();
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void unlinkingWithCurrentVersionWorks() throws Exception {
        mvc.perform(post("/admin/tags/BELLA234/release").with(csrf()).param("version", "0"))
                .andExpect(flash().attribute("message", containsString("inte längre kopplad")));
        commit();

        Pet bella = pets.findById("BELLA234").orElseThrow();
        assertThat(bella.getOwner()).isNull();
        assertThat(bella.getVersion()).isEqualTo(1L);
    }

    @Test
    void claimingATagRaisesItsVersion() {
        pets.save(new Pet("FREE2345"));
        commit();

        pets.claimIfUnowned("FREE2345", users.findByPublicId(annaId).orElseThrow(), Instant.now());

        assertThat(pets.findById("FREE2345").orElseThrow().getVersion()).isEqualTo(1L);
    }
}
