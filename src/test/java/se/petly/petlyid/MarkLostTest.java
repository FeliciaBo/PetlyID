package se.petly.petlyid;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetRepository;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;

import static org.assertj.core.api.Assertions.assertThat;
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

/**
 * An owner can report their pet as lost, and found again. While it is lost, the public tag
 * page clearly says so to whoever scans the tag.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class MarkLostTest {

    private static final String LOST_TITLE = "Anmäld som försvunnen";

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PetRepository pets;
    @Autowired EntityManager em;

    @BeforeEach
    void setUp() {
        AppUser anna = users.save(new AppUser("anna@test.se", "{noop}secret-password", Role.OWNER));
        users.save(new AppUser("bertil@test.se", "{noop}secret-password", Role.OWNER));
        users.save(new AppUser("admin@test.se", "{noop}secret-password", Role.ADMIN));
        Pet bella = new Pet("BELLA234");
        bella.setOwner(anna);
        bella.setPetName("Bella");
        bella.setContactPhone("070-123 45 67");
        pets.save(bella);
        commit();
    }

    private void commit() {
        em.flush();
        em.clear();
    }

    private Pet bella() {
        return pets.findById("BELLA234").orElseThrow();
    }

    @Test
    void tagPageIsNormalUntilReportedLost() throws Exception {
        mvc.perform(get("/t/BELLA234"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString(LOST_TITLE))))
                .andExpect(content().string(not(containsString("lost-banner"))));
    }

    @Test
    void ownerMarksLostAndFinderSeesIt() throws Exception {
        mvc.perform(post("/pets/BELLA234/lost").with(csrf()).with(user("anna@test.se").roles("OWNER")))
                .andExpect(redirectedUrl("/pets/BELLA234/edit#lost"));
        commit();
        assertThat(bella().isLost()).isTrue();

        // a finder (not logged in) sees the banner, and can still call the owner
        mvc.perform(get("/t/BELLA234"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("lost-banner")))
                .andExpect(content().string(containsString(LOST_TITLE)))
                .andExpect(content().string(containsString(bella().getLostDate().toString())))
                .andExpect(content().string(containsString("tel:070-123 45 67")));

        // the owner sees it on the edit page and on My pets
        mvc.perform(get("/pets/BELLA234/edit").with(user("anna@test.se").roles("OWNER")))
                .andExpect(content().string(containsString("Hittat! Ta bort anmälan")));
        mvc.perform(get("/my/pets").with(user("anna@test.se").roles("OWNER")))
                .andExpect(content().string(containsString("chip lost")));
    }

    @Test
    void foundAgainRemovesTheBanner() throws Exception {
        mvc.perform(post("/pets/BELLA234/lost").with(csrf()).with(user("anna@test.se").roles("OWNER")));
        commit();
        mvc.perform(post("/pets/BELLA234/found").with(csrf()).with(user("anna@test.se").roles("OWNER")))
                .andExpect(redirectedUrl("/pets/BELLA234/edit#lost"));
        commit();

        assertThat(bella().isLost()).isFalse();
        mvc.perform(get("/t/BELLA234"))
                .andExpect(content().string(not(containsString(LOST_TITLE))));
    }

    @Test
    void markingLostTwiceKeepsTheFirstDate() throws Exception {
        mvc.perform(post("/pets/BELLA234/lost").with(csrf()).with(user("anna@test.se").roles("OWNER")));
        commit();
        var first = bella().getLostSince();
        mvc.perform(post("/pets/BELLA234/lost").with(csrf()).with(user("anna@test.se").roles("OWNER")));
        commit();
        assertThat(bella().getLostSince()).isEqualTo(first);
    }

    @Test
    void anotherOwnerCannotMarkSomeoneElsesPet() throws Exception {
        mvc.perform(post("/pets/BELLA234/lost").with(csrf()).with(user("bertil@test.se").roles("OWNER")))
                .andExpect(status().isForbidden());
        commit();
        assertThat(bella().isLost()).isFalse();
    }

    @Test
    void visitorsAreSentToLogin() throws Exception {
        mvc.perform(post("/pets/BELLA234/lost").with(csrf()))
                .andExpect(redirectedUrlPattern("**/login"));
        commit();
        assertThat(bella().isLost()).isFalse();
    }

    @Test
    void adminCanMarkAnyPet() throws Exception {
        mvc.perform(post("/pets/BELLA234/lost").with(csrf()).with(user("admin@test.se").roles("ADMIN")))
                .andExpect(redirectedUrl("/pets/BELLA234/edit#lost"));
        commit();
        assertThat(bella().isLost()).isTrue();
    }

    @Test
    void unlinkingTheTagClearsTheLostReport() throws Exception {
        mvc.perform(post("/pets/BELLA234/lost").with(csrf()).with(user("anna@test.se").roles("OWNER")));
        commit();
        mvc.perform(post("/admin/tags/BELLA234/release").with(csrf())
                        .with(user("admin@test.se").roles("ADMIN")).param("version", String.valueOf(bella().getVersion())))
                .andExpect(redirectedUrl("/admin"));
        commit();
        assertThat(bella().isLost()).isFalse();
    }
}
