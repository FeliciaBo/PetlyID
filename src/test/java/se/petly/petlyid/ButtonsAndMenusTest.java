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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Buttons with icons on My pets, and the less used admin tag actions under a "More" menu.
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
    void petTileButtonsHaveIconsAndKeepTheirText() throws Exception {
        mvc.perform(get("/my/pets"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("href=\"/pets/BILLY234/edit\" title=\"Edit\""),
                        containsString("href=\"/t/BILLY234\" title=\"View\""),
                        containsString("class=\"btn-icon\""),
                        containsString("<span class=\"label\">Edit</span>"),
                        containsString("<span class=\"label\">View</span>"))));
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void adminExportsAreUnderMore() throws Exception {
        mvc.perform(get("/admin"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("<details class=\"more-menu\">"),
                        containsString("<span>More</span>"),
                        containsString("href=\"/admin/tags/export.xlsx\""),
                        containsString("href=\"/admin/print\""),
                        containsString("href=\"/admin/archive.zip\""))));
    }
}
