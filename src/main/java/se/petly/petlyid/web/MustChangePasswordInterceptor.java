package se.petly.petlyid.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import se.petly.petlyid.user.AppUserRepository;

/**
 * After an admin reset their password, a user is sent to the Change password page
 * from every logged-in page until they have chosen a new one. Public pages and Log out
 * still work, and so does Profile (where Log out is). Registered for the logged-in pages in WebConfig.
 */
@Component
public class MustChangePasswordInterceptor implements HandlerInterceptor {

    private final AppUserRepository users;

    public MustChangePasswordInterceptor(AppUserRepository users) {
        this.users = users;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return true;
        }
        boolean mustChange = users.findByEmailIgnoreCase(auth.getName())
                .map(u -> u.isMustChangePassword())
                .orElse(false);
        if (mustChange) {
            response.sendRedirect(request.getContextPath() + "/my/password");
            return false;
        }
        return true;
    }
}
