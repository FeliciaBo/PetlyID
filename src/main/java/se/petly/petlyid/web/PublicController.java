package se.petly.petlyid.web;

import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetService;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;

import java.util.Locale;
import java.util.Objects;

/** Pages anyone can open without logging in. */
@Controller
public class PublicController {

    private final PetService petService;
    private final AppUserRepository users;
    private final PasswordEncoder encoder;

    public PublicController(PetService petService, AppUserRepository users, PasswordEncoder encoder) {
        this.petService = petService;
        this.users = users;
        this.encoder = encoder;
    }

    @GetMapping("/")
    public String home() {
        return "index";
    }

    /** The page the QR code opens. */
    @GetMapping("/t/{code}")
    public String tag(@PathVariable String code, Model model) {
        Pet pet = petService.get(code);
        model.addAttribute("pet", pet);
        return tagView(pet);
    }

    /** Which template shows a scanned tag. Also used by the static archive, so both always match. */
    public static String tagView(Pet pet) {
        if (pet.isRetired()) {
            return "tag-retired"; // never 404: the QR code is printed and someone scanned it
        }
        return pet.isClaimed() ? "tag" : "tag-unclaimed";
    }

    @GetMapping("/login")
    public String login() {
        return "login";
    }

    @GetMapping("/register")
    public String registerForm(Model model) {
        model.addAttribute("form", new RegisterForm());
        return "register";
    }

    private static final String EMAIL_TAKEN = "An account with this email already exists";

    /** Anyone can create an owner account. Admins are only made by other admins. */
    @PostMapping("/register")
    public String register(@Valid @ModelAttribute("form") RegisterForm form, BindingResult result) {
        if (!Objects.equals(form.getPassword(), form.getConfirmPassword())) {
            result.rejectValue("confirmPassword", "mismatch", "The passwords don't match");
        }
        if (form.getEmail() != null && users.existsByEmailIgnoreCase(form.getEmail().trim())) {
            result.rejectValue("email", "taken", EMAIL_TAKEN);
        }
        if (result.hasErrors()) {
            return "register";
        }
        String email = form.getEmail().trim().toLowerCase(Locale.ROOT);
        try {
            // flush now, so a duplicate email fails here and not after the redirect
            users.saveAndFlush(new AppUser(email, encoder.encode(form.getPassword()), Role.OWNER));
        } catch (DataIntegrityViolationException e) {
            // Someone registered the same email between the check above and this insert.
            // The unique constraint on app_user.email stopped it; show the normal message.
            result.rejectValue("email", "taken", EMAIL_TAKEN);
            return "register";
        }
        return "redirect:/login?registered";
    }
}
