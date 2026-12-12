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
import se.petly.petlyid.pet.PetStatus;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tags and users are never deleted. A retired tag's printed QR code still works
 * ("no longer in use", never 404) and can't be activated or edited again.
 * A removed user is disabled: they can't log in and their tags are unlinked.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class RetireInsteadOfDeleteTest {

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
        bella.setContactPhone("0701234567");
        bella.setOwner(anna);
        pets.save(bella);
        pets.save(new Pet("FREE2345"));
        commit();
    }

    /** Ends the "request" like a real commit would. */
    private void commit() {
        em.flush();
        em.clear();
    }

    private void retire(String code) {
        Pet pet = pets.findById(code).orElseThrow();
        pet.retire();
        commit();
    }

    // ---------- tags ----------

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void retiringKeepsTheRowAndUnlinksTheOwner() throws Exception {
        mvc.perform(post("/admin/tags/BELLA234/retire").with(csrf()).param("version", "0"))
                .andExpect(status().is3xxRedirection());
        commit();

        Pet bella = pets.findById("BELLA234").orElseThrow();
        assertThat(bella.getStatus()).isEqualTo(PetStatus.RETIRED);
        assertThat(bella.getOwner()).isNull();
    }

    @Test
    void scanningRetiredTagSaysNoLongerInUseNot404() throws Exception {
        retire("BELLA234");

        mvc.perform(get("/t/BELLA234"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("används inte längre")))
                .andExpect(content().string(not(containsString("0701234567"))));
    }

    @Test
    @WithMockUser(username = "anna@test.se", roles = "OWNER")
    void retiredTagCannotBeActivated() throws Exception {
        retire("FREE2345");

        mvc.perform(post("/my/claim/FREE2345").with(csrf()).param("petName", "Rex"))
                .andExpect(status().isGone());
        commit();
        assertThat(pets.findById("FREE2345").orElseThrow().getOwner()).isNull();
    }

    @Test
    void conditionalClaimSkipsRetiredTags() {
        retire("FREE2345");

        int claimed = pets.claimIfUnowned("FREE2345", users.findByPublicId(annaId).orElseThrow(), Instant.now());

        assertThat(claimed).isZero();
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void retiredTagCannotBeEditedEvenByAdmin() throws Exception {
        retire("BELLA234");

        mvc.perform(post("/pets/BELLA234/edit").with(csrf())
                        .param("petName", "Back again").param("version", "1"))
                .andExpect(status().isGone());
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void retiredTagIsLeftOutOfAdminListAndPrinting() throws Exception {
        retire("FREE2345");

        mvc.perform(get("/admin"))
                .andExpect(content().string(not(containsString("FREE2345"))));
        mvc.perform(get("/admin/print"))
                .andExpect(content().string(not(containsString("FREE2345"))));
    }

    // ---------- users ----------

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void removingUserDisablesThemAndUnlinksTheirTags() throws Exception {
        mvc.perform(post("/admin/users/" + annaId + "/disable").with(csrf()).param("version", "0"))
                .andExpect(status().is3xxRedirection());
        commit();

        AppUser anna = users.findByPublicId(annaId).orElseThrow(); // row is kept
        assertThat(anna.isEnabled()).isFalse();
        assertThat(pets.findById("BELLA234").orElseThrow().getOwner()).isNull();
    }

    @Test
    void disabledUserCannotLogIn() throws Exception {
        users.findByPublicId(annaId).orElseThrow().disable();
        commit();

        mvc.perform(formLogin("/login").user("anna@test.se").password("secret-password"))
                .andExpect(redirectedUrl("/login?error"));
    }

    @Test
    void enabledUserCanStillLogIn() throws Exception {
        mvc.perform(formLogin("/login").user("anna@test.se").password("secret-password"))
                .andExpect(redirectedUrl("/my/pets"));
    }

    @Test
    @WithMockUser(username = "anna@test.se", roles = "OWNER")
    void disabledUserIsRefusedEvenWithAnOpenSession() throws Exception {
        users.findByPublicId(annaId).orElseThrow().disable();
        commit();

        mvc.perform(get("/my/pets")).andExpect(status().isForbidden());
    }
}
