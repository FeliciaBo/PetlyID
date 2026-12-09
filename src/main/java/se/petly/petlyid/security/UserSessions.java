package se.petly.petlyid.security;

import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

/**
 * Signs a user out on every device. Used when an admin changes someone's role, resets their
 * password or removes them, so the change applies at once instead of at their next login.
 * (Before this, someone whose admin role was taken away kept the admin pages until they
 * logged out, because the role is saved in the login session.)
 *
 * The signed-out user sees the login page with a short "you have been logged out" note.
 *
 * The list of sessions lives in this app's memory, like the sessions themselves. That's
 * right for one app instance (Render, today). With several instances, both the sessions
 * and this list would have to move to a shared store such as Spring Session JDBC.
 */
@Component
public class UserSessions {

    private final SessionRegistry registry;

    public UserSessions(SessionRegistry registry) {
        this.registry = registry;
    }

    public void signOutEverywhere(String email) {
        for (Object principal : registry.getAllPrincipals()) {
            if (principal instanceof UserDetails user && user.getUsername().equalsIgnoreCase(email)) {
                registry.getAllSessions(principal, false).forEach(SessionInformation::expireNow);
            }
        }
    }
}
