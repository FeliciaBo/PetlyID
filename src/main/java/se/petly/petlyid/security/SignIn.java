package se.petly.petlyid.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy;
import org.springframework.security.web.authentication.session.ConcurrentSessionControlAuthenticationStrategy;
import org.springframework.security.web.authentication.session.RegisterSessionAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Logs in a user who just created their account, so they don't have to type the same
 * email and password again on the login page.
 *
 * Does what the login form does after a correct password: a new session id (so an id
 * someone planted before can't be used), the "one session per account" bookkeeping
 * (SecurityConfig, UserSessions), and the login saved in the session.
 */
@Component
public class SignIn {

    private final AppUserDetailsService userDetails;
    private final SessionAuthenticationStrategy sessionStrategy;
    private final SecurityContextRepository contextRepository = new HttpSessionSecurityContextRepository();

    public SignIn(AppUserDetailsService userDetails, SessionRegistry sessionRegistry) {
        this.userDetails = userDetails;
        ConcurrentSessionControlAuthenticationStrategy oneSession =
                new ConcurrentSessionControlAuthenticationStrategy(sessionRegistry);
        oneSession.setMaximumSessions(1); // same as maximumSessions(1) in SecurityConfig
        this.sessionStrategy = new CompositeSessionAuthenticationStrategy(List.of(
                oneSession,
                new ChangeSessionIdAuthenticationStrategy(),
                new RegisterSessionAuthenticationStrategy(sessionRegistry)));
    }

    /** Only call this right after the account was created with the password the user typed. */
    public Authentication newAccount(String email, HttpServletRequest request, HttpServletResponse response) {
        UserDetails user = userDetails.loadUserByUsername(email);
        Authentication auth = UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities());
        sessionStrategy.onAuthentication(auth, request, response);
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);
        contextRepository.saveContext(context, request, response);
        return auth;
    }
}
