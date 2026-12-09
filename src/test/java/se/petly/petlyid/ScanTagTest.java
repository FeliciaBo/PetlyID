package se.petly.petlyid;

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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * "Scan the tag" on Add a pet: the button starts hidden (the script shows it only when the
 * browser can use the camera), the texts are translated, and the scripts are served from our
 * own server to everyone (the page itself still needs a login).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ScanTagTest {

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PetRepository pets;

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void addPetPageHasAHiddenScanButtonAndTheCodeField() throws Exception {
        users.save(new AppUser("owner@test.se", "{noop}secret-password", Role.OWNER));
        mvc.perform(get("/my/pets/add"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("id=\"scan-open\" class=\"block big\" hidden"),
                        containsString("Skanna brickan"),
                        containsString("data-aim=\"Rikta kameran mot QR-koden på brickan.\""),
                        containsString("src=\"/js/jsQR.js\""),
                        containsString("src=\"/js/scan-tag.js\""),
                        containsString("name=\"code\""))));
        mvc.perform(get("/my/pets/add").param("lang", "en"))
                .andExpect(content().string(containsString("Scan the tag")));
    }

    // ---------- typing the code is for admins only ----------

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void ownersOnlyGetTheScannerNotTheCodeField() throws Exception {
        users.save(new AppUser("owner@test.se", "{noop}secret-password", Role.OWNER));
        mvc.perform(get("/my/pets/add"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("id=\"scan-open\""),
                        containsString("<input type=\"hidden\" name=\"code\""),
                        containsString("id=\"scan-unavailable\""),
                        containsString("Skanna QR-koden på brickan med mobilens kamera."),
                        not(containsString("Brickans kod")),
                        not(containsString("eller skriv in koden")),
                        not(containsString("id=\"add-pet-continue\"")))));
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void anOwnerCantSendATypedCode() throws Exception {
        users.save(new AppUser("owner@test.se", "{noop}secret-password", Role.OWNER));
        pets.save(new Pet("FREE2345"));
        mvc.perform(get("/my/pets/add").param("code", "FREE2345"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/my/pets/add").param("code", "FREE2345").param("scanned", ""))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void anOwnerCanStillActivateAScannedTag() throws Exception {
        users.save(new AppUser("owner@test.se", "{noop}secret-password", Role.OWNER));
        pets.save(new Pet("FREE2345"));
        mvc.perform(get("/my/pets/add").param("code", "FREE2345").param("scanned", "1"))
                .andExpect(redirectedUrl("/my/claim/FREE2345"));
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void adminsGetTheCodeFieldAndCanTypeACode() throws Exception {
        users.save(new AppUser("admin@test.se", "{noop}secret-password", Role.ADMIN));
        pets.save(new Pet("FREE2345"));
        mvc.perform(get("/my/pets/add"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("id=\"scan-open\""),
                        containsString("Brickans kod"),
                        containsString("eller skriv in koden"),
                        containsString("id=\"add-pet-continue\""),
                        not(containsString("id=\"scan-unavailable\"")))));
        mvc.perform(get("/my/pets/add").param("code", "free2345"))
                .andExpect(redirectedUrl("/my/claim/FREE2345"));
    }

    @Test
    void scriptsAreServed() throws Exception {
        mvc.perform(get("/js/scan-tag.js")).andExpect(status().isOk());
        mvc.perform(get("/js/jsQR.js")).andExpect(status().isOk());
    }
}
