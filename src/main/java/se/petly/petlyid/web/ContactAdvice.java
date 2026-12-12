package se.petly.petlyid.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Gives every page ${contactEmail}: Petly ID's own contact address (CONTACT_EMAIL),
 * shown in the footer on every page. null when it is set to an empty value.
 */
@ControllerAdvice
public class ContactAdvice {

    private final String contactEmail;

    public ContactAdvice(@Value("${app.contact.email:}") String contactEmail) {
        this.contactEmail = contactEmail.isBlank() ? null : contactEmail.trim();
    }

    @ModelAttribute("contactEmail")
    public String contactEmail() {
        return contactEmail;
    }
}
