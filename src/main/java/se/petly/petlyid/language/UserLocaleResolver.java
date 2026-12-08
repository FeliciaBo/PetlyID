package se.petly.petlyid.language;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.i18n.LocaleContext;
import org.springframework.context.i18n.SimpleTimeZoneAwareLocaleContext;
import org.springframework.context.i18n.TimeZoneAwareLocaleContext;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.i18n.CookieLocaleResolver;
import se.petly.petlyid.user.AppUserRepository;

import java.time.Duration;
import java.util.Locale;

/**
 * Finds the language of a request: the "lang" cookie if there is one, else Swedish.
 * Only Swedish and English exist; anything else counts as Swedish.
 * When a logged-in user switches language, the choice is also saved on their account,
 * so it follows them to other devices (LanguageLoginHandler sets it again at login).
 */
public class UserLocaleResolver extends CookieLocaleResolver {

    public static final Locale SWEDISH = Locale.forLanguageTag("sv");
    public static final Locale ENGLISH = Locale.ENGLISH;
    static final String COOKIE_NAME = "lang";

    private final AppUserRepository users;

    public UserLocaleResolver(AppUserRepository users) {
        super(COOKIE_NAME);
        this.users = users;
        setDefaultLocale(SWEDISH); // no cookie: Swedish, whatever the browser's language is
        setCookieMaxAge(Duration.ofDays(365));
    }

    /** "en" (or en-GB, en-US ...) is English; everything else is Swedish. */
    public static Locale supported(Locale locale) {
        return locale != null && ENGLISH.getLanguage().equals(locale.getLanguage()) ? ENGLISH : SWEDISH;
    }

    /** Same as supported(), from a stored "sv"/"en" (null = never chosen = Swedish). */
    public static Locale fromCode(String code) {
        return code == null ? SWEDISH : supported(Locale.forLanguageTag(code));
    }

    @Override
    public Locale resolveLocale(HttpServletRequest request) {
        return supported(super.resolveLocale(request));
    }

    @Override
    public LocaleContext resolveLocaleContext(HttpServletRequest request) {
        LocaleContext context = super.resolveLocaleContext(request);
        return new SimpleTimeZoneAwareLocaleContext(supported(context.getLocale()),
                ((TimeZoneAwareLocaleContext) context).getTimeZone());
    }

    /** Called by the ?lang= switch: remembers the choice in the cookie and on the account. */
    @Override
    public void setLocale(HttpServletRequest request, HttpServletResponse response, Locale locale) {
        Locale chosen = supported(locale);
        remember(request, response, chosen);
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)) {
            users.updateLanguage(auth.getName(), chosen.getLanguage());
        }
    }

    /** Only sets the cookie (used at login, where the language comes from the account). */
    void remember(HttpServletRequest request, HttpServletResponse response, Locale locale) {
        super.setLocale(request, response, supported(locale));
    }

    /** True if this browser has picked a language before (has the cookie). */
    static boolean hasCookie(HttpServletRequest request) {
        if (request.getCookies() == null) {
            return false;
        }
        for (var cookie : request.getCookies()) {
            if (COOKIE_NAME.equals(cookie.getName())) {
                return true;
            }
        }
        return false;
    }
}
