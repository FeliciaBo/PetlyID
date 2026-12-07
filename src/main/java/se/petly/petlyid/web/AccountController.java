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

import java.util.Objects;

/**
 * A logged-in user's own account. For now only "change password":
 * you must know your current password, there is no email reset.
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

    @GetMapping("/my/password")
    public String form(@AuthenticationPrincipal UserDetails principal, Model model) {
        currentUser.require(principal);
        model.addAttribute("form", new ChangePasswordForm());
        return "change-password";
    }

    @PostMapping("/my/password")
    public String change(@Valid @ModelAttribute("form") ChangePasswordForm form, BindingResult result,
                         @AuthenticationPrincipal UserDetails principal, RedirectAttributes redirect) {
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
            return "change-password";
        }
        me.changePasswordHash(encoder.encode(form.getNewPassword()));
        users.save(me);
        redirect.addFlashAttribute("message", "Password changed ✓");
        return "redirect:/my/pets";
    }
}
