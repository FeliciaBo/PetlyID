package se.petly.petlyid.web;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Gives every page ${currentPath}, so the menu can mark the page you are on,
 * and ${langUrlSv} / ${langUrlEn}: this same page in Swedish / English (the SV | EN switch).
 */
@ControllerAdvice
public class CurrentPathAdvice {

    @ModelAttribute("currentPath")
    public String currentPath(HttpServletRequest request) {
        return request.getRequestURI().substring(request.getContextPath().length());
    }

    @ModelAttribute("langUrlSv")
    public String langUrlSv(HttpServletRequest request) {
        return samePageIn("sv", request);
    }

    @ModelAttribute("langUrlEn")
    public String langUrlEn(HttpServletRequest request) {
        return samePageIn("en", request);
    }

    /** The page's own address (keeping e.g. ?version=3) with lang=... added. */
    private static String samePageIn(String language, HttpServletRequest request) {
        // On an error page, use the address that failed, not /error
        Object failed = request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI);
        boolean isError = failed instanceof String;
        String path = isError ? (String) failed : request.getRequestURI();
        String query = isError ? null : request.getQueryString();
        return UriComponentsBuilder.fromPath(path)
                .query(query)
                .replaceQueryParam("lang", language)
                .build()
                .toUriString();
    }
}
