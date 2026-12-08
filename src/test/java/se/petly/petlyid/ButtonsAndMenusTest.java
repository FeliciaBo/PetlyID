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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * My pets tiles: an Edit button with an icon, and a tap anywhere else opens the pet; and the less used admin tag actions under a "More" menu.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ButtonsAndMenusTest {

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PetRepository pets;

    @BeforeEach
    void setUp() {
        AppUser owner = users.save(new AppUser("owner@test.se", "{noop}secret-password", Role.OWNER));
        users.save(new AppUser("admin@test.se", "{noop}secret-password", Role.ADMIN));
        Pet billy = new Pet("BILLY234");
        billy.setPetName("Billy");
        billy.setOwner(owner);
        pets.save(billy);
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void petTileHasAnEditButtonAndTheTileOpensThePet() throws Exception {
        mvc.perform(get("/my/pets"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("class=\"tile-open\" href=\"/t/BILLY234\">Billy</a>"),
                        containsString("href=\"/pets/BILLY234/edit\" aria-label=\"Ändra Billy\""),
                        containsString("class=\"btn-icon\""),
                        containsString("<span>Ändra</span>"),
                        not(containsString(">Visa<")))));
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void adminExportsAreUnderMore() throws Exception {
        mvc.perform(get("/admin"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("<details class=\"more-menu\">"),
                        containsString("<span>Mer</span>"),
                        containsString("href=\"/admin/tags/export.xlsx\""),
                        containsString("href=\"/admin/print\""),
                        containsString("href=\"/admin/archive.zip\""))));
    }
}
