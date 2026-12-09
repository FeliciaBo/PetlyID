package se.petly.petlyid.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import se.petly.petlyid.web.InputLimits;

import java.io.IOException;

/**
 * Runs before Spring Security checks the password on POST /login. If the email has had
 * too many attempts, the password is not checked at all and the user gets the normal
 * "Wrong email or password" page, so there's no hint that the account is locked.
 * Created in SecurityConfig (not a @Component, so it isn't registered twice).
 */
public class LoginRateLimitFilter extends OncePerRequestFilter {

    private final LoginAttemptService loginAttempts;

    public LoginRateLimitFilter(LoginAttemptService loginAttempts) {
        this.loginAttempts = loginAttempts;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return !("POST".equals(request.getMethod()) && "/login".equals(path));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String username = request.getParameter("username");
        String password = request.getParameter("password");
        // Too long to be a real account: refuse without touching the database
        // (login_attempt.email is varchar(255), so saving it would fail with an error page).
        boolean tooLong = (username != null && username.length() > InputLimits.EMAIL)
                || (password != null && password.length() > InputLimits.CURRENT_PASSWORD_MAX);
        if (tooLong || !loginAttempts.tryAttempt(username)) {
            response.sendRedirect(request.getContextPath() + "/login?error");
            return;
        }
        chain.doFilter(request, response);
    }
}
