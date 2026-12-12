package se.petly.petlyid.language;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;

import java.io.IOException;

/**
 * After a successful login: switch to the language saved on the account. If the account
 * has none yet, the language picked on this browser before logging in is saved instead.
 * Then goes on as before: back to the page the user wanted, else My pets.
 */
@Component
public class LanguageLoginHandler extends SavedRequestAwareAuthenticationSuccessHandler {

    private final AppUserRepository users;
    private final UserLocaleResolver localeResolver;

    public LanguageLoginHandler(AppUserRepository users, UserLocaleResolver localeResolver) {
        this.users = users;
        this.localeResolver = localeResolver;
        setDefaultTargetUrl("/my/pets");
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws ServletException, IOException {
        applyLanguage(request, response, authentication.getName());
        super.onAuthenticationSuccess(request, response, authentication);
    }

    /** The language part of logging in. Also used when a new account is logged in straight away. */
    public void applyLanguage(HttpServletRequest request, HttpServletResponse response, String email) {
        String saved = users.findByEmailIgnoreCase(email)
                .map(AppUser::getLanguage).orElse(null);
        if (saved != null) {
            localeResolver.remember(request, response, UserLocaleResolver.fromCode(saved));
        } else if (UserLocaleResolver.hasCookie(request)) {
            users.updateLanguage(email, localeResolver.resolveLocale(request).getLanguage());
        }
    }
}
