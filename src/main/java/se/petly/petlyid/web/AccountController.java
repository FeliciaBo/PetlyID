package se.petly.petlyid.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import se.petly.petlyid.pet.PetRepository;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import se.petly.petlyid.security.CurrentUser;
import se.petly.petlyid.user.AccountDeletionService;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;

/**
 * A logged-in user's own account: the Profile page shows the email and when they joined,
 * a "Change password" button that opens its own page (you must know your current password,
 * there is no email reset), the Log out button, and "Delete account" (which first opens a confirm page).
 */
@Controller
public class AccountController {

    private final CurrentUser currentUser;
    private final AppUserRepository users;
    private final PasswordEncoder encoder;
    private final PetRepository pets;
    private final AccountDeletionService accountDeletion;

    public AccountController(CurrentUser currentUser, AppUserRepository users, PasswordEncoder encoder,
                             PetRepository pets, AccountDeletionService accountDeletion) {
        this.currentUser = currentUser;
        this.users = users;
        this.encoder = encoder;
        this.pets = pets;
        this.accountDeletion = accountDeletion;
    }

    /** Dates on the page are shown in Swedish time. */
    private static final ZoneId ZONE = ZoneId.of("Europe/Stockholm");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH);

    @GetMapping("/my/profile")
    public String profile(@AuthenticationPrincipal UserDetails principal, Model model) {
        AppUser me = currentUser.require(principal);
        return profilePage(me, model);
    }

    private String profilePage(AppUser me, Model model) {
        model.addAttribute("me", me);
        model.addAttribute("memberSince", me.getCreatedAt() == null ? null
                : LocalDate.ofInstant(me.getCreatedAt(), ZONE).format(DATE));
        return "profile";
    }

    /** Change password: its own page, opened with the button on the Profile page. */
    @GetMapping("/my/password")
    public String passwordPage(@AuthenticationPrincipal UserDetails principal, Model model) {
        AppUser me = currentUser.require(principal);
        model.addAttribute("form", new ChangePasswordForm());
        return passwordPage(me, model);
    }

    private String passwordPage(AppUser me, Model model) {
        model.addAttribute("me", me);
        return "change-password";
    }

    @PostMapping("/my/password")
    public String change(@Valid @ModelAttribute("form") ChangePasswordForm form, BindingResult result,
                         @AuthenticationPrincipal UserDetails principal, Model model, RedirectAttributes redirect) {
        AppUser me = currentUser.require(principal);
        if (form.getCurrentPassword() != null && !form.getCurrentPassword().isEmpty()
                && !encoder.matches(form.getCurrentPassword(), me.getPasswordHash())) {
            result.rejectValue("currentPassword", "wrong", me.isMustChangePassword()
                    ? "That's not the temporary password" : "That's not your current password");
        }
        if (!Objects.equals(form.getNewPassword(), form.getConfirmPassword())) {
            result.rejectValue("confirmPassword", "mismatch", "The passwords don't match");
        }
        if (!result.hasFieldErrors("newPassword") && Objects.equals(form.getNewPassword(), form.getCurrentPassword())) {
            result.rejectValue("newPassword", "same", "The new password must be different from the current one");
        }
        if (result.hasErrors()) {
            return passwordPage(me, model);
        }
        me.changePasswordHash(encoder.encode(form.getNewPassword()));
        users.save(me);
        redirect.addFlashAttribute("message", "Password changed ✓");
        return "redirect:/my/profile";
    }

    // ---------- delete account ----------

    private static final String ADMIN_CANT_DELETE =
            "Admins can't delete their own account. Ask another admin to make you an owner first.";

    /** Confirm page shown before deleting. Nothing changes here. Names the tags that will be reset. */
    @GetMapping("/my/delete")
    public String confirmDelete(@AuthenticationPrincipal UserDetails principal, Model model,
                                RedirectAttributes redirect) {
        AppUser me = currentUser.require(principal);
        if (me.isAdmin()) {
            redirect.addFlashAttribute("error", ADMIN_CANT_DELETE);
            return "redirect:/my/profile";
        }
        return deletePage(me, model);
    }

    private String deletePage(AppUser me, Model model) {
        model.addAttribute("me", me);
        model.addAttribute("pets", pets.findByOwnerOrderByPetNameAsc(me));
        return "delete-account";
    }

    /**
     * Deletes the account after checking the password (so someone at an unlocked phone can't),
     * then logs out and goes to the start page.
     */
    @PostMapping("/my/delete")
    public String delete(@RequestParam(defaultValue = "") String password,
                         @AuthenticationPrincipal UserDetails principal, Authentication authentication,
                         HttpServletRequest request, HttpServletResponse response,
                         Model model, RedirectAttributes redirect) {
        AppUser me = currentUser.require(principal);
        if (me.isAdmin()) {
            redirect.addFlashAttribute("error", ADMIN_CANT_DELETE);
            return "redirect:/my/profile";
        }
        if (!encoder.matches(password, me.getPasswordHash())) {
            model.addAttribute("passwordError", "That's not your password");
            return deletePage(me, model);
        }
        accountDeletion.deleteOwnAccount(me);
        new SecurityContextLogoutHandler().logout(request, response, authentication);
        return "redirect:/?deleted";
    }
}
