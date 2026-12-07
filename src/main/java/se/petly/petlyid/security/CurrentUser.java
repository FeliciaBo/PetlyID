package se.petly.petlyid.security;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;

/** Turns the logged-in principal into our AppUser (with fresh role from the database). */
@Component
public class CurrentUser {

    private final AppUserRepository users;

    public CurrentUser(AppUserRepository users) {
        this.users = users;
    }

    public AppUser require(UserDetails principal) {
        if (principal == null) {
            throw new AccessDeniedException("Not logged in");
        }
        AppUser user = users.findByEmailIgnoreCase(principal.getUsername())
                .orElseThrow(() -> new AccessDeniedException("Account no longer exists"));
        if (!user.isEnabled()) {
            // Disabled while logged in: refuse right away, not only at the next login
            throw new AccessDeniedException("Account disabled");
        }
        return user;
    }
}
