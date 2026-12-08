package se.petly.petlyid;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import se.petly.petlyid.security.LoginAttemptService;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;
import se.petly.petlyid.user.TemporaryPasswords;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * There is no email reset, so an admin resets a forgotten password: a confirm page first,
 * then a temporary password shown once. The owner logs in with it and must choose a new
 * password before using any other logged-in page.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AdminResetPasswordTest {

    private static final String OLD = "old-password-123";
    private static final String NEW = "new-password-456";
    private static final String STALE = "Någon annan har ändrat det här";

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired LoginAttemptService loginAttempts;
    @Autowired EntityManager em;

    Long annaId;
    Long adminId;

    @BeforeEach
    void setUp() {
        annaId = users.save(new AppUser("anna@test.se", encoder.encode(OLD), Role.OWNER)).getId();
        adminId = users.save(new AppUser("admin@test.se", encoder.encode(OLD), Role.ADMIN)).getId();
        commit();
    }

    private void commit() {
        em.flush();
        em.clear();
    }

    private AppUser anna() {
        return users.findById(annaId).orElseThrow();
    }

    /** Runs the reset as the admin and returns the temporary password shown on the done page. */
    private String reset() throws Exception {
        MvcResult result = mvc.perform(post("/admin/users/" + annaId + "/reset-password").with(csrf())
                        .with(user("admin@test.se").roles("ADMIN"))
                        .param("version", anna().getVersion().toString()))
                .andExpect(redirectedUrl("/admin/users/" + annaId + "/reset-password/done"))
                .andReturn();
        commit();
        return (String) result.getFlashMap().get("temporaryPassword");
    }

    // ---------- temporary passwords ----------

    @Test
    void temporaryPasswordsAreLongEnoughAndEasyToRead() {
        String p = TemporaryPasswords.generate();
        assertThat(p).matches("[a-z2-9]{4}-[a-z2-9]{4}-[a-z2-9]{4}");
        assertThat(p).doesNotContain("0", "1", "o", "l", "i");
        assertThat(TemporaryPasswords.generate()).isNotEqualTo(p);
    }

    // ---------- admin side ----------

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void usersPageLinksToConfirmPageForOthersOnly() throws Exception {
        mvc.perform(get("/admin/users"))
                .andExpect(content().string(allOf(
                        containsString("/admin/users/" + annaId + "/reset-password?version=0"),
                        not(containsString("/admin/users/" + adminId + "/reset-password")))));
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void confirmPageChangesNothing() throws Exception {
        mvc.perform(get("/admin/users/" + annaId + "/reset-password").param("version", "0"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("Återställa lösenordet för anna@test.se?"),
                        containsString("visas bara en gång"),
                        containsString("action=\"/admin/users/" + annaId + "/reset-password\""),
                        containsString("name=\"version\" value=\"0\""),
                        containsString("Bekräfta återställning"),
                        containsString("Avbryt"))));
        commit();

        assertThat(encoder.matches(OLD, anna().getPasswordHash())).isTrue();
        assertThat(anna().isMustChangePassword()).isFalse();
    }

    @Test
    void confirmSetsTemporaryPasswordAndShowsItOnce() throws Exception {
        String temporary = reset();

        assertThat(temporary).isNotBlank();
        assertThat(anna().getPasswordHash()).doesNotContain(temporary);
        assertThat(encoder.matches(temporary, anna().getPasswordHash())).isTrue();
        assertThat(encoder.matches(OLD, anna().getPasswordHash())).isFalse();
        assertThat(anna().isMustChangePassword()).isTrue();

        // Shown on the done page...
        mvc.perform(get("/admin/users/" + annaId + "/reset-password/done")
                        .with(user("admin@test.se").roles("ADMIN"))
                        .flashAttr("temporaryPassword", temporary)
                        .flashAttr("resetEmail", "anna@test.se"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(content().string(allOf(containsString(temporary), containsString("anna@test.se"))));
        // ...but not when the page is opened again
        mvc.perform(get("/admin/users/" + annaId + "/reset-password/done")
                        .with(user("admin@test.se").roles("ADMIN")))
                .andExpect(redirectedUrl("/admin/users"));
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void changeSinceAdminPageIsRefused() throws Exception {
        mvc.perform(post("/admin/users/" + annaId + "/role").with(csrf())
                .param("role", "ADMIN").param("version", "0"));
        commit();

        mvc.perform(get("/admin/users/" + annaId + "/reset-password").param("version", "0"))
                .andExpect(redirectedUrl("/admin/users"))
                .andExpect(flash().attribute("error", containsString(STALE)));
        mvc.perform(post("/admin/users/" + annaId + "/reset-password").with(csrf()).param("version", "0"))
                .andExpect(redirectedUrl("/admin/users"))
                .andExpect(flash().attribute("error", containsString(STALE)));
        commit();

        assertThat(encoder.matches(OLD, anna().getPasswordHash())).isTrue();
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void adminCantResetOwnPasswordHere() throws Exception {
        mvc.perform(get("/admin/users/" + adminId + "/reset-password").param("version", "0"))
                .andExpect(redirectedUrl("/admin/users"))
                .andExpect(flash().attribute("error", containsString("profilsida")));
        mvc.perform(post("/admin/users/" + adminId + "/reset-password").with(csrf()).param("version", "0"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "anna@test.se", roles = "OWNER")
    void ownersCantResetPasswords() throws Exception {
        mvc.perform(get("/admin/users/" + adminId + "/reset-password").param("version", "0"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/admin/users/" + adminId + "/reset-password").with(csrf()).param("version", "0"))
                .andExpect(status().isForbidden());
    }

    // ---------- owner side ----------

    @Test
    void ownerLogsInWithTemporaryPasswordAndMustChangeItFirst() throws Exception {
        String temporary = reset();

        mvc.perform(formLogin("/login").user("anna@test.se").password(OLD)).andExpect(unauthenticated());
        mvc.perform(formLogin("/login").user("anna@test.se").password(temporary)).andExpect(authenticated());

        // Every logged-in page sends her to Change password until she has chosen a new password
        for (String page : new String[] {"/my/pets", "/my/pets/add", "/pets/BELLA234/edit"}) {
            mvc.perform(get(page).with(user("anna@test.se").roles("OWNER")))
                    .andExpect(redirectedUrl("/my/password"));
        }
        // Profile still opens, so she can log out
        mvc.perform(get("/my/profile").with(user("anna@test.se").roles("OWNER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("action=\"/logout\"")));
        // Public pages (like a scanned tag) still work
        mvc.perform(get("/t/NOSUCH23").with(user("anna@test.se").roles("OWNER"))).andExpect(status().isNotFound());

        mvc.perform(get("/my/password").with(user("anna@test.se").roles("OWNER")))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("En admin har återställt ditt lösenord"),
                        containsString("Tillfälligt lösenord"))));

        mvc.perform(post("/my/password").with(csrf()).with(user("anna@test.se").roles("OWNER"))
                        .param("currentPassword", temporary)
                        .param("newPassword", NEW)
                        .param("confirmPassword", NEW))
                .andExpect(redirectedUrl("/my/profile"));
        commit();

        assertThat(anna().isMustChangePassword()).isFalse();
        assertThat(encoder.matches(NEW, anna().getPasswordHash())).isTrue();
        mvc.perform(get("/my/pets").with(user("anna@test.se").roles("OWNER"))).andExpect(status().isOk());
        mvc.perform(get("/my/profile").with(user("anna@test.se").roles("OWNER")))
                .andExpect(content().string(not(containsString("En admin har återställt ditt lösenord"))));
    }

    @Test
    void wrongTemporaryPasswordIsRefused() throws Exception {
        reset();

        mvc.perform(post("/my/password").with(csrf()).with(user("anna@test.se").roles("OWNER"))
                        .param("currentPassword", "not-the-temporary-one")
                        .param("newPassword", NEW)
                        .param("confirmPassword", NEW))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("inte det tillfälliga lösenordet")));
        commit();

        assertThat(anna().isMustChangePassword()).isTrue();
    }

    @Test
    void resetLiftsTheLoginLockout() throws Exception {
        for (int i = 0; i < 6; i++) {
            loginAttempts.tryAttempt("anna@test.se");
        }
        String temporary = reset();

        mvc.perform(formLogin("/login").user("anna@test.se").password(temporary)).andExpect(authenticated());
    }
}
