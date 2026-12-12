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

/** Petly ID's contact address (CONTACT_EMAIL) is in the footer of every page, as a mailto link. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ContactEmailTest {

    private static final String LINK = "href=\"mailto:petly.id.uf@outlook.com\"";

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;

    @Test
    void publicPagesShowTheContactAddress() throws Exception {
        for (String page : new String[] {"/", "/login", "/register", "/privacy"}) {
            mvc.perform(get(page)).andExpect(content().string(allOf(
                    containsString("class=\"site-footer\""),
                    containsString("Kontakt"),
                    containsString(LINK))));
        }
    }

    @Test
    void englishSaysContact() throws Exception {
        mvc.perform(get("/").param("lang", "en"))
                .andExpect(content().string(allOf(containsString("Contact"), containsString(LINK))));
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void loggedInPagesShowTheContactAddress() throws Exception {
        users.save(new AppUser("owner@test.se", "{noop}secret-password", Role.OWNER));
        mvc.perform(get("/my/pets/add"))
                .andExpect(content().string(containsString(LINK)));
    }
}
