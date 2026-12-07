package se.petly.petlyid.web;

import jakarta.validation.Valid;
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

    /** Anyone can create an owner account. Admins are only made by other admins. */
    @PostMapping("/register")
    public String register(@Valid @ModelAttribute("form") RegisterForm form, BindingResult result) {
        if (!Objects.equals(form.getPassword(), form.getConfirmPassword())) {
            result.rejectValue("confirmPassword", "mismatch", "The passwords don't match");
        }
        if (form.getEmail() != null && users.existsByEmailIgnoreCase(form.getEmail().trim())) {
            result.rejectValue("email", "taken", "An account with this email already exists");
        }
        if (result.hasErrors()) {
            return "register";
        }
        String email = form.getEmail().trim().toLowerCase(Locale.ROOT);
        users.save(new AppUser(email, encoder.encode(form.getPassword()), Role.OWNER));
        return "redirect:/login?registered";
    }
}
