package se.petly.petlyid;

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

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The admin tag list can show all tags, only linked ones, or only unlinked ones. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AdminTagFilterTest {

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PetRepository pets;

    @BeforeEach
    void setUp() {
        AppUser anna = users.save(new AppUser("anna@test.se", "{noop}secret-password", Role.OWNER));
        users.save(new AppUser("admin@test.se", "{noop}secret-password", Role.ADMIN));
        Pet linked = new Pet("LINKAAAA");
        linked.setOwner(anna);
        pets.save(linked);
        pets.save(new Pet("FREEAAAA"));
        pets.save(new Pet("FREEBBBB"));
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void allTagsByDefaultWithCounts() throws Exception {
        mvc.perform(get("/admin"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString(">LINKAAAA<"),
                        containsString(">FREEAAAA<"),
                        containsString("Kopplade"),
                        containsString("Ej kopplade"),
                        containsString("href=\"/admin?show=linked\""),
                        containsString("href=\"/admin?show=unlinked\""))));
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void linkedShowsOnlyClaimedTags() throws Exception {
        mvc.perform(get("/admin").param("show", "linked"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString(">LINKAAAA<"),
                        not(containsString(">FREEAAAA<")),
                        not(containsString(">FREEBBBB<")),
                        matchesPattern("(?s).*<a[^>]*href=\"/admin\\?show=linked\"[^>]*aria-current=\"true\"[^>]*class=\"selected\".*"),
                        not(matchesPattern("(?s).*<a[^>]*href=\"/admin\"[^>]*class=\"selected\".*")))));
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void unlinkedShowsOnlyUnclaimedTags() throws Exception {
        mvc.perform(get("/admin").param("show", "unlinked"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        not(containsString(">LINKAAAA<")),
                        containsString(">FREEAAAA<"),
                        containsString(">FREEBBBB<"))));
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void unknownValueShowsEverything() throws Exception {
        mvc.perform(get("/admin").param("show", "nonsense"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString(">LINKAAAA<"),
                        containsString(">FREEAAAA<"))));
    }
}
