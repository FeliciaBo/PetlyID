package se.petly.petlyid.web;

import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import se.petly.petlyid.security.CurrentUser;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;

/**
 * A logged-in user's own account: the Profile page shows the email and when they joined,
 * and has the "change password" form (you must know your current password, there is no email reset)
 * and the Log out button.
 */
@Controller
public class AccountController {

    private final CurrentUser currentUser;
    private final AppUserRepository users;
    private final PasswordEncoder encoder;

    public AccountController(CurrentUser currentUser, AppUserRepository users, PasswordEncoder encoder) {
        this.currentUser = currentUser;
        this.users = users;
        this.encoder = encoder;
    }

    /** Dates on the page are shown in Swedish time. */
    private static final ZoneId ZONE = ZoneId.of("Europe/Stockholm");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH);

    @GetMapping("/my/profile")
    public String profile(@AuthenticationPrincipal UserDetails principal, Model model) {
        AppUser me = currentUser.require(principal);
        model.addAttribute("form", new ChangePasswordForm());
        return profilePage(me, model);
    }

    private String profilePage(AppUser me, Model model) {
        model.addAttribute("me", me);
        model.addAttribute("memberSince", me.getCreatedAt() == null ? null
                : LocalDate.ofInstant(me.getCreatedAt(), ZONE).format(DATE));
        return "profile";
    }

    /** The old address of the change password page. */
    @GetMapping("/my/password")
    public String oldPasswordPage() {
        return "redirect:/my/profile";
    }

    @PostMapping("/my/password")
    public String change(@Valid @ModelAttribute("form") ChangePasswordForm form, BindingResult result,
                         @AuthenticationPrincipal UserDetails principal, Model model, RedirectAttributes redirect) {
        AppUser me = currentUser.require(principal);
        if (form.getCurrentPassword() != null && !form.getCurrentPassword().isEmpty()
                && !encoder.matches(form.getCurrentPassword(), me.getPasswordHash())) {
            result.rejectValue("currentPassword", "wrong", "That's not your current password");
        }
        if (!Objects.equals(form.getNewPassword(), form.getConfirmPassword())) {
            result.rejectValue("confirmPassword", "mismatch", "The passwords don't match");
        }
        if (!result.hasFieldErrors("newPassword") && Objects.equals(form.getNewPassword(), form.getCurrentPassword())) {
            result.rejectValue("newPassword", "same", "The new password must be different from the current one");
        }
        if (result.hasErrors()) {
            return profilePage(me, model);
        }
        me.changePasswordHash(encoder.encode(form.getNewPassword()));
        users.save(me);
        redirect.addFlashAttribute("message", "Password changed ✓");
        return "redirect:/my/profile";
    }
}
