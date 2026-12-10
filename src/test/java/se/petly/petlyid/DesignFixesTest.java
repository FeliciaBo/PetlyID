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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * Small UX rules: a logged-in user lands on My pets, the "photo too big" message starts hidden
 * (and the CSS really hides it), and the start page has a QR code (of itself) with "Petly ID"
 * curved above it, instead of the cartoon animals.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class DesignFixesTest {

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PetRepository pets;

    @BeforeEach
    void setUp() {
        AppUser owner = users.save(new AppUser("owner@test.se", "{noop}secret-password", Role.OWNER));
        Pet bella = new Pet("BELLA234");
        bella.setPetName("Bella");
        bella.setOwner(owner);
        pets.save(bella);
    }

    @Test
    void visitorSeesStartPageAndLogin() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk()).andExpect(view().name("index"));
        mvc.perform(get("/login")).andExpect(status().isOk()).andExpect(view().name("login"));
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void loggedInUserGoesToMyPets() throws Exception {
        mvc.perform(get("/")).andExpect(redirectedUrl("/my/pets"));
        mvc.perform(get("/login")).andExpect(redirectedUrl("/my/pets"));
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void photoTooBigMessageStartsHidden() throws Exception {
        mvc.perform(get("/pets/BELLA234/edit"))
                .andExpect(status().isOk())
                .andExpect(content().string(matchesPattern("(?s).*<span class=\"field-error photo-too-big\" hidden>.*")));
    }

    @Test
    void hiddenAlwaysWinsInTheStylesheet() throws Exception {
        // .field-error sets display: block, which used to override the hidden attribute
        mvc.perform(get("/css/style.css"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("[hidden] { display: none !important; }")));
    }

    @Test
    void startPageShowsAQrCodeAndNoMascotAnywhere() throws Exception {
        mvc.perform(get("/")).andExpect(content().string(allOf(
                containsString("class=\"hero-qr\""), containsString("aria-label=\"QR-kod till den här sidan\""),
                containsString(">Petly ID</textPath>"),
                not(containsString("hero-paw")), not(containsString("mascot")))));
        mvc.perform(get("/login")).andExpect(content().string(not(containsString("mascot"))));
        mvc.perform(get("/register")).andExpect(content().string(not(containsString("mascot"))));
        mvc.perform(get("/t/BELLA234")).andExpect(content().string(not(containsString("mascot"))));
    }
}
