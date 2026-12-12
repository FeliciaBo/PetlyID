package se.petly.petlyid.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.session.HttpSessionEventPublisher;
import se.petly.petlyid.language.LanguageLoginHandler;

/**
 * Who can open which pages:
 *   Visitor (not logged in): home page, scanned tag pages, login, register, privacy
 *   Owner:  + "My pets", activating tags, editing their own pets and photos (checked in PetService),
 *           changing their own password (/my/password), deleting their own account (/my/delete,
 *           owners only, checked in AccountController)
 *   Admin:  + everything under /admin, and editing every pet
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, LoginAttemptService loginAttempts,
                                   LanguageLoginHandler languageLoginHandler,
                                   SessionRegistry sessionRegistry) throws Exception {
        http
            // Max 5 login attempts per email per 15 minutes (LoginAttemptService)
            .addFilterBefore(new LoginRateLimitFilter(loginAttempts), UsernamePasswordAuthenticationFilter.class)
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/", "/t/**", "/login", "/register", "/privacy",
                                 "/css/**", "/images/**", "/js/**", "/error").permitAll()
                .requestMatchers("/admin/**").hasRole("ADMIN")
                .requestMatchers("/my/**", "/pets/*/edit", "/pets/*/photo", "/pets/*/photo/remove",
                                 "/pets/*/lost", "/pets/*/found").hasAnyRole("OWNER", "ADMIN")
                // Anything not listed above is blocked, so a new URL is closed until it gets a rule
                .anyRequest().denyAll())
            .formLogin(form -> form
                .loginPage("/login")
                // switch to the user's saved language, then go back to the page they wanted
                // (e.g. "activate this tag"), else My pets
                .successHandler(languageLoginHandler)
                .permitAll())
            // An upload from an edit page whose login or token ran out goes back to that page
            .exceptionHandling(ex -> ex.accessDeniedHandler(new ExpiredPageHandler()))
            // One signed-in session per account. Logging in somewhere new signs out the old
            // session (on its next click it goes to the login page with a note), so a phone left
            // logged in at a friend's place is signed out as soon as you log in again yourself.
            .sessionManagement(session -> session
                .maximumSessions(1)
                .sessionRegistry(sessionRegistry)
                .expiredUrl("/login?signedOut"))
            .logout(logout -> logout
                .logoutSuccessUrl("/?logout")
                .permitAll());
        // CSRF protection is on by default; Thymeleaf adds the token to every th:action form.
        return http.build();
    }

    /** Keeps track of who is logged in where (see UserSessions). */
    @Bean
    SessionRegistry sessionRegistry() {
        return new SessionRegistryImpl();
    }

    /** Tells the registry when a session ends (logout or timeout), so it doesn't fill up. */
    @Bean
    static HttpSessionEventPublisher httpSessionEventPublisher() {
        return new HttpSessionEventPublisher();
    }

    /** Stores passwords as bcrypt hashes. */
    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }
}
