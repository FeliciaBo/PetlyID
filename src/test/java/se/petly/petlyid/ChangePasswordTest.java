package se.petly.petlyid;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * A logged-in owner changes their password on the Profile page by typing the current one
 * plus the new one twice.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ChangePasswordTest {

    private static final String OLD = "old-password-123";
    private static final String NEW = "new-password-456";

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder encoder;

    @BeforeEach
    void setUp() {
        users.save(new AppUser("owner@test.se", encoder.encode(OLD), Role.OWNER));
    }

    private static MockHttpServletRequestBuilder change(String current, String newPassword, String confirm) {
        return post("/my/password").with(csrf())
                .param("currentPassword", current)
                .param("newPassword", newPassword)
                .param("confirmPassword", confirm);
    }

    private String storedHash() {
        return users.findByEmailIgnoreCase("owner@test.se").orElseThrow().getPasswordHash();
    }

    @Test
    void visitorIsSentToLogin() throws Exception {
        mvc.perform(get("/my/profile"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void profileHasAButtonToTheChangePasswordPage() throws Exception {
        mvc.perform(get("/my/profile"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("href=\"/my/password\""),
                        not(containsString("aria-controls=\"currentPassword\"")))));
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void changePasswordPageHasThreeFieldsWithShowPasswordToggles() throws Exception {
        mvc.perform(get("/my/password"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("aria-controls=\"currentPassword\""),
                        containsString("aria-controls=\"newPassword\""),
                        containsString("aria-controls=\"confirmPassword\""))));
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void correctCurrentPasswordChangesIt() throws Exception {
        mvc.perform(change(OLD, NEW, NEW))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/my/profile"));

        assertThat(encoder.matches(NEW, storedHash())).isTrue();
        assertThat(encoder.matches(OLD, storedHash())).isFalse();
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void wrongCurrentPasswordIsRefused() throws Exception {
        mvc.perform(change("not-my-password", NEW, NEW))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("That&#39;s not your current password")));

        assertThat(encoder.matches(OLD, storedHash())).isTrue();
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void mismatchedConfirmationIsRefused() throws Exception {
        mvc.perform(change(OLD, NEW, "something-else-789"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("The passwords don&#39;t match")));

        assertThat(encoder.matches(OLD, storedHash())).isTrue();
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void tooShortNewPasswordIsRefused() throws Exception {
        mvc.perform(change(OLD, "short", "short"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("at least 10 characters")));

        assertThat(encoder.matches(OLD, storedHash())).isTrue();
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void samePasswordAgainIsRefused() throws Exception {
        mvc.perform(change(OLD, OLD, OLD))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("must be different")));
    }

    @Test
    void withoutCsrfTokenNothingChanges() throws Exception {
        mvc.perform(post("/my/password")
                        .with(user("owner@test.se").roles("OWNER"))
                        .param("currentPassword", OLD)
                        .param("newPassword", NEW)
                        .param("confirmPassword", NEW))
                .andExpect(status().isForbidden());

        assertThat(encoder.matches(OLD, storedHash())).isTrue();
    }
}
