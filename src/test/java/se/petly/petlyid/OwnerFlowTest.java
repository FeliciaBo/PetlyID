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
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * The owner pages are split up: My pets lists pets with a "+" to add one (by tag code),
 * and Profile holds the account details, a button to Change password (its own page) and Log out.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class OwnerFlowTest {

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PetRepository pets;

    @BeforeEach
    void setUp() {
        users.save(new AppUser("owner@test.se", "{noop}secret-password", Role.OWNER));
        pets.save(new Pet("FREE2345"));
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void myPetsHasAPlusToAddAPet() throws Exception {
        mvc.perform(get("/my/pets"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("href=\"/my/pets/add\""),
                        containsString("aria-label=\"Lägg till ett djur\""),
                        not(containsString("/my/password")))));
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void addPetPageExplainsTagsAndAsksForTheCode() throws Exception {
        mvc.perform(get("/my/pets/add"))
                .andExpect(status().isOk())
                .andExpect(view().name("add-pet"))
                .andExpect(content().string(containsString("Varje djur behöver en Petly ID-bricka")));
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void knownCodeGoesToActivate() throws Exception {
        mvc.perform(get("/my/pets/add").param("code", " free2345 ").param("scanned", "1"))
                .andExpect(redirectedUrl("/my/claim/FREE2345"));
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void unknownCodeShowsAMessage() throws Exception {
        mvc.perform(get("/my/pets/add").param("code", "NOPE9999").param("scanned", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Vi hittade ingen bricka med den koden")));
    }

    @Test
    void visitorsCantOpenAddPetOrProfile() throws Exception {
        mvc.perform(get("/my/pets/add")).andExpect(redirectedUrlPattern("**/login"));
        mvc.perform(get("/my/profile")).andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void profileShowsEmailAndLogOut() throws Exception {
        mvc.perform(get("/my/profile"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("owner@test.se"),
                        containsString("Byt lösenord"),
                        containsString("action=\"/logout\""))));
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void changePasswordIsItsOwnPage() throws Exception {
        mvc.perform(get("/my/password"))
                .andExpect(status().isOk())
                .andExpect(view().name("change-password"))
                .andExpect(content().string(containsString("href=\"/my/profile\" aria-current=\"page\"")));
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void menuHasProfileInsteadOfLogOut() throws Exception {
        mvc.perform(get("/my/pets"))
                .andExpect(content().string(allOf(
                        containsString("href=\"/my/profile\""),
                        not(containsString("Logga ut")))));
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void bottomBarMarksTheCurrentPage() throws Exception {
        mvc.perform(get("/my/profile"))
                .andExpect(content().string(allOf(
                        containsString("class=\"tabbar\""),
                        containsString("href=\"/my/pets/add\""),
                        containsString("href=\"/my/profile\" aria-current=\"page\""))));
    }

    @Test
    void visitorsHaveNoBottomBar() throws Exception {
        mvc.perform(get("/login")).andExpect(content().string(not(containsString("tabbar"))));
    }
}
