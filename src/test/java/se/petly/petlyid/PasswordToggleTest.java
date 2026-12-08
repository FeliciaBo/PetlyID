package se.petly.petlyid;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The sign-in and register pages have a real, labelled button next to each password
 * field that shows or hides the password.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PasswordToggleTest {

    @Autowired MockMvc mvc;

    @Test
    void loginPageHasToggleForPassword() throws Exception {
        mvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("id=\"password\""),
                        containsString("aria-controls=\"password\""),
                        containsString("aria-label=\"Visa lösenord\""),
                        containsString("aria-pressed=\"false\""))));
    }

    @Test
    void registerPageHasToggleForBothPasswords() throws Exception {
        mvc.perform(get("/register"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("aria-controls=\"password\""),
                        containsString("aria-controls=\"confirmPassword\""))));
    }
}
