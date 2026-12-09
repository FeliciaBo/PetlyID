package se.petly.petlyid;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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

    @Test
    void scriptsAreServed() throws Exception {
        mvc.perform(get("/js/scan-tag.js")).andExpect(status().isOk());
        mvc.perform(get("/js/jsQR.js")).andExpect(status().isOk());
    }
}
