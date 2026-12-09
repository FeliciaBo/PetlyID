package se.petly.petlyid.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A too-big photo is refused before any controller runs, so it can't be handled in
 * OwnerController. This sends the owner back to the edit page with a clear message
 * instead of an error page. (The edit page's script also checks the size before uploading.)
 */
@ControllerAdvice
public class PhotoUploadAdvice {

    private final Messages messages;

    public PhotoUploadAdvice(Messages messages) {
        this.messages = messages;
    }

    private static final Pattern PHOTO_URL = Pattern.compile("^/pets/([A-Za-z0-9]{1,32})/photo$");

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public String tooBig(HttpServletRequest request, RedirectAttributes redirect) {
        redirect.addFlashAttribute(OwnerController.PHOTO_ERROR, messages.get("photo.tooBig", OwnerController.MAX_UPLOAD_MB));
        Matcher m = PHOTO_URL.matcher(request.getRequestURI().substring(request.getContextPath().length()));
        return m.matches() ? OwnerController.photoSection(m.group(1)) : "redirect:/my/pets";
    }
}
