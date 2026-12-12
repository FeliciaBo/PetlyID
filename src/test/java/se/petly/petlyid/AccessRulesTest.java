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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Checks the hierarchy: visitor (no account) < owner < admin.
 * These run in GitHub Actions on every push; Render only deploys if they pass.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AccessRulesTest {

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PetRepository pets;

    @BeforeEach
    void setUp() {
        AppUser owner = users.save(new AppUser("owner@test.se", "{noop}secret-password", Role.OWNER));
        AppUser other = users.save(new AppUser("other@test.se", "{noop}secret-password", Role.OWNER));
        users.save(new AppUser("admin@test.se", "{noop}secret-password", Role.ADMIN));

        Pet bella = new Pet("BELLA234");
        bella.setPetName("Bella");
        bella.setOwner(owner);
        pets.save(bella);

        Pet rex = new Pet("REX23456");
        rex.setPetName("Rex");
        rex.setOwner(other);
        pets.save(rex);

        pets.save(new Pet("FREE2345")); // not activated
    }

    // ---------- visitor (not logged in) ----------

    @Test
    void visitorCanSeeActivatedTag() throws Exception {
        mvc.perform(get("/t/BELLA234"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Bella")));
    }

    @Test
    void visitorSeesActivatePageForNewTag() throws Exception {
        mvc.perform(get("/t/FREE2345"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("inte aktiverad än")));
    }

    @Test
    void unknownTagGives404() throws Exception {
        mvc.perform(get("/t/NOPE9999")).andExpect(status().isNotFound());
    }

    @Test
    void visitorIsSentToLoginForOwnerPages() throws Exception {
        mvc.perform(get("/my/pets")).andExpect(status().is3xxRedirection());
    }

    @Test
    void visitorCannotEditAnything() throws Exception {
        mvc.perform(post("/pets/BELLA234/edit").param("contactPhone", "070-123 45 67").with(csrf()).param("petName", "Hacked"))
                .andExpect(status().is3xxRedirection());
        assertThat(pets.findById("BELLA234").orElseThrow().getPetName()).isEqualTo("Bella");
    }

    @Test
    void visitorCannotOpenAdmin() throws Exception {
        mvc.perform(get("/admin")).andExpect(status().is3xxRedirection());
    }

    // ---------- owner ----------

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void ownerCanEditOwnPet() throws Exception {
        mvc.perform(post("/pets/BELLA234/edit").param("contactPhone", "070-123 45 67").with(csrf()).param("petName", "Bella Updated").param("version", "0"))
                .andExpect(status().is3xxRedirection());
        assertThat(pets.findById("BELLA234").orElseThrow().getPetName()).isEqualTo("Bella Updated");
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void ownerCannotEditSomeoneElsesPet() throws Exception {
        mvc.perform(post("/pets/REX23456/edit").param("contactPhone", "070-123 45 67").with(csrf()).param("petName", "Hacked"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void ownerCannotOpenAdmin() throws Exception {
        mvc.perform(get("/admin")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void postWithoutCsrfTokenIsRejected() throws Exception {
        mvc.perform(post("/pets/BELLA234/edit").param("contactPhone", "070-123 45 67").param("petName", "Hacked"))
                .andExpect(status().isForbidden());
        assertThat(pets.findById("BELLA234").orElseThrow().getPetName()).isEqualTo("Bella");
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void unlistedUrlIsDeniedEvenWhenLoggedIn() throws Exception {
        mvc.perform(get("/not-a-real-page")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void ownerCanActivateNewTag() throws Exception {
        mvc.perform(post("/my/claim/FREE2345").with(csrf()).param("petName", "Rex"))
                .andExpect(status().is3xxRedirection());
        assertThat(pets.findById("FREE2345").orElseThrow().getOwner().getEmail()).isEqualTo("owner@test.se");
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void ownerCannotTakeSomeoneElsesTag() throws Exception {
        mvc.perform(post("/my/claim/REX23456").with(csrf()).param("petName", "Mine"))
                .andExpect(status().isConflict());
    }

    // ---------- admin ----------

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void adminCanEditAnyPet() throws Exception {
        mvc.perform(post("/pets/REX23456/edit").param("contactPhone", "070-123 45 67").with(csrf()).param("petName", "Rex Updated").param("version", "0"))
                .andExpect(status().is3xxRedirection());
        assertThat(pets.findById("REX23456").orElseThrow().getPetName()).isEqualTo("Rex Updated");
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void adminCanOpenAdminPage() throws Exception {
        mvc.perform(get("/admin")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void adminCanCreateTags() throws Exception {
        long before = pets.count();
        mvc.perform(post("/admin/tags/generate").with(csrf()).param("count", "5"))
                .andExpect(status().is3xxRedirection());
        assertThat(pets.count()).isEqualTo(before + 5);
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void adminCanExportTagsForPrinter() throws Exception {
        mvc.perform(get("/admin/tags/export.xlsx"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void ownerCannotExportTags() throws Exception {
        mvc.perform(get("/admin/tags/export.xlsx")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void adminCannotDemoteThemselves() throws Exception {
        UUID myId = users.findByEmailIgnoreCase("admin@test.se").orElseThrow().getPublicId();
        mvc.perform(post("/admin/users/" + myId + "/role").with(csrf()).param("role", "OWNER").param("version", "0"))
                .andExpect(status().isBadRequest());
    }
}
