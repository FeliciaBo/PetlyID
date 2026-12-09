package se.petly.petlyid.security;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.access.AccessDeniedHandlerImpl;
import org.springframework.security.web.csrf.CsrfException;

import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A photo upload sent from an edit page that was opened before the server restarted (a new
 * version on Render, or the server waking up after a quiet spell) or before the login ran out
 * carries a security token the server no longer knows. Instead of the bare "not allowed" page,
 * the owner goes back to the edit page (logging in again first if needed), which says the page
 * had expired and asks them to choose the photo again. Every other refusal is unchanged.
 */
public class ExpiredPageHandler implements AccessDeniedHandler {

    /** Added to the edit page's address; the page then shows editPet.photoExpired. */
    public static final String PHOTO_EXPIRED_PARAM = "photoExpired";

    private static final Pattern PHOTO_URL = Pattern.compile("^/pets/([A-Za-z0-9]{1,32})/photo$");

    private final AccessDeniedHandler fallback = new AccessDeniedHandlerImpl();

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException denied) throws IOException, ServletException {
        if (denied instanceof CsrfException) {
            String path = request.getRequestURI().substring(request.getContextPath().length());
            Matcher m = PHOTO_URL.matcher(path);
            if (m.matches()) {
                response.sendRedirect(request.getContextPath() + "/pets/" + m.group(1) + "/edit?" + PHOTO_EXPIRED_PARAM + "#photo");
                return;
            }
        }
        fallback.handle(request, response, denied);
    }
}
