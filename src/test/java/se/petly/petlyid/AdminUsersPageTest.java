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
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Users have their own page, one step in from Admin, with a search on email and a role filter.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AdminUsersPageTest {

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;

    @BeforeEach
    void setUp() {
        users.save(new AppUser("anna@test.se", "{noop}secret-password", Role.OWNER));
        users.save(new AppUser("bertil@example.com", "{noop}secret-password", Role.OWNER));
        users.save(new AppUser("admin@test.se", "{noop}secret-password", Role.ADMIN));
        AppUser gone = users.save(new AppUser("gone@test.se", "{noop}secret-password", Role.OWNER));
        gone.disable();
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void adminPageLinksToUsersPageInsteadOfListingThem() throws Exception {
        mvc.perform(get("/admin"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("href=\"/admin/users\""),
                        containsString("3 användare"),
                        not(containsString("anna@test.se")))));
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void usersPageListsEveryActiveUser() throws Exception {
        mvc.perform(get("/admin/users"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("anna@test.se"),
                        containsString("bertil@example.com"),
                        containsString("admin@test.se (du)"),
                        not(containsString("gone@test.se")))));
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void searchMatchesPartOfTheEmailIgnoringCase() throws Exception {
        mvc.perform(get("/admin/users").param("q", "  EXAMPLE "))
                .andExpect(content().string(allOf(
                        containsString("bertil@example.com"),
                        not(containsString("anna@test.se")),
                        containsString("Visar 1 av 3 användare"),
                        containsString("value=\"EXAMPLE\""))));
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void roleFilterShowsOnlyThatRole() throws Exception {
        mvc.perform(get("/admin/users").param("role", "OWNER"))
                .andExpect(content().string(allOf(
                        containsString("anna@test.se"),
                        containsString("bertil@example.com"),
                        not(containsString("admin@test.se (du)")))));
        mvc.perform(get("/admin/users").param("role", "ADMIN"))
                .andExpect(content().string(allOf(
                        containsString("admin@test.se (du)"),
                        not(containsString("anna@test.se")))));
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void searchAndFilterTogether() throws Exception {
        mvc.perform(get("/admin/users").param("q", "test.se").param("role", "OWNER"))
                .andExpect(content().string(allOf(
                        containsString("anna@test.se"),
                        not(containsString("bertil@example.com")),
                        not(containsString("admin@test.se (du)")))));
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void noMatchSaysSo() throws Exception {
        mvc.perform(get("/admin/users").param("q", "nobody"))
                .andExpect(content().string(allOf(
                        containsString("Ingen användare matchar"),
                        containsString("Rensa"))));
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void pageIsInEnglishToo() throws Exception {
        mvc.perform(get("/admin/users").param("lang", "en").param("q", "nobody"))
                .andExpect(content().string(allOf(
                        containsString("Search by email"),
                        containsString("All roles"),
                        containsString("No users match"))));
    }

    @Test
    @WithMockUser(username = "anna@test.se", roles = "OWNER")
    void ownersCantSeeUsersPage() throws Exception {
        mvc.perform(get("/admin/users")).andExpect(status().isForbidden());
    }
}
