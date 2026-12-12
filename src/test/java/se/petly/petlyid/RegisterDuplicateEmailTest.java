package se.petly.petlyid;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Two people registering the same email at the same moment: both pass the
 * "does this email exist?" check, the database's unique constraint stops the second
 * insert, and the second person gets the normal form error instead of an error page.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class RegisterDuplicateEmailTest {

    private static final String TAKEN = "Det finns redan ett konto med den här e-posten";

    @Autowired MockMvc mvc;
    @MockitoSpyBean AppUserRepository users;

    @Test
    void secondRegistrationThatPassedTheCheckGetsFriendlyMessage() throws Exception {
        users.saveAndFlush(new AppUser("anna@test.se", "{noop}secret-password", Role.OWNER));
        // Simulate the race: the check runs before the first registration was saved
        doReturn(false).when(users).existsByEmailIgnoreCase(anyString());

        mvc.perform(post("/register").with(csrf())
                        .param("email", "Anna@test.se")
                        .param("password", "another-password")
                        .param("confirmPassword", "another-password"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(TAKEN)));
    }

    @Test
    void normalDuplicateIsStillCaughtByTheCheck() throws Exception {
        users.saveAndFlush(new AppUser("bob@test.se", "{noop}secret-password", Role.OWNER));

        mvc.perform(post("/register").with(csrf())
                        .param("email", "bob@test.se")
                        .param("password", "another-password")
                        .param("confirmPassword", "another-password"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(TAKEN)));
    }

    @Test
    void newEmailRegisters() throws Exception {
        mvc.perform(post("/register").with(csrf())
                        .param("email", "new@test.se")
                        .param("password", "a-good-password")
                        .param("confirmPassword", "a-good-password"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/my/pets")); // logged in straight away
    }
}
