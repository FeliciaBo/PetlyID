package se.petly.petlyid.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import se.petly.petlyid.pet.PetRepository;
import se.petly.petlyid.privacy.DataExportService;
import se.petly.petlyid.security.CurrentUser;
import se.petly.petlyid.user.AccountDeletionService;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Objects;

/**
 * A logged-in user's own account: the Profile page shows the email and when they joined,
 * a "Change password" button that opens its own page (you must know your current password,
 * there is no email reset), the Log out button, "Download my data" (a ZIP file) and
 * "Delete account" (which first opens a confirm page).
 */
@Controller
public class AccountController {

    private final CurrentUser currentUser;
    private final AppUserRepository users;
    private final PasswordEncoder encoder;
    private final PetRepository pets;
    private final AccountDeletionService accountDeletion;
    private final Messages messages;
    private final DataExportService dataExport;

    public AccountController(CurrentUser currentUser, AppUserRepository users, PasswordEncoder encoder,
                             PetRepository pets, AccountDeletionService accountDeletion, Messages messages,
                             DataExportService dataExport) {
        this.currentUser = currentUser;
        this.users = users;
        this.encoder = encoder;
        this.pets = pets;
        this.accountDeletion = accountDeletion;
        this.messages = messages;
        this.dataExport = dataExport;
    }

    /** Dates on the page are shown in Swedish time. */
    private static final ZoneId ZONE = ZoneId.of("Europe/Stockholm");

    @GetMapping("/my/profile")
    public String profile(@AuthenticationPrincipal UserDetails principal, Model model) {
        AppUser me = currentUser.require(principal);
        return profilePage(me, model);
    }

    private String profilePage(AppUser me, Model model) {
        model.addAttribute("me", me);
        model.addAttribute("memberSince", me.getCreatedAt() == null ? null
                : LocalDate.ofInstant(me.getCreatedAt(), ZONE)
                        // "7 december 2026" in Swedish, "7 December 2026" in English
                        .format(DateTimeFormatter.ofPattern("d MMMM yyyy", LocaleContextHolder.getLocale())));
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
                && !result.hasFieldErrors("currentPassword")
                && !encoder.matches(form.getCurrentPassword(), me.getPasswordHash())) {
            result.rejectValue("currentPassword", me.isMustChangePassword()
                    ? "error.password.wrongTemporary" : "error.password.wrong");
        }
        if (!Objects.equals(form.getNewPassword(), form.getConfirmPassword())) {
            result.rejectValue("confirmPassword", "error.password.mismatch");
        }
        if (!result.hasFieldErrors("newPassword") && InputLimits.passwordTooLong(form.getNewPassword())) {
            result.rejectValue("newPassword", "error.password.tooLong");
        }
        if (!result.hasFieldErrors("newPassword") && Objects.equals(form.getNewPassword(), form.getCurrentPassword())) {
            result.rejectValue("newPassword", "error.password.same");
        }
        if (result.hasErrors()) {
            return passwordPage(me, model);
        }
        me.changePasswordHash(encoder.encode(form.getNewPassword()));
        users.save(me);
        redirect.addFlashAttribute("message", messages.get("flash.passwordChanged"));
        return "redirect:/my/profile";
    }

    // ---------- download my data ----------

    /** A ZIP with everything stored about the logged-in user (see DataExportService). */
    @GetMapping("/my/data")
    public ResponseEntity<byte[]> downloadData(@AuthenticationPrincipal UserDetails principal) {
        AppUser me = currentUser.require(principal);
        String fileName = "petly-id-" + LocalDate.now(ZONE) + ".zip";
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/zip"))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(fileName).build().toString())
                // personal data: never keep a copy in a browser or proxy cache
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(dataExport.exportZip(me));
    }

    // ---------- delete account ----------

    /** Key in messages.properties. */
    private static final String ADMIN_CANT_DELETE = "profile.adminCantDelete";

    /** Confirm page shown before deleting. Nothing changes here. Names the tags that will be reset. */
    @GetMapping("/my/delete")
    public String confirmDelete(@AuthenticationPrincipal UserDetails principal, Model model,
                                RedirectAttributes redirect) {
        AppUser me = currentUser.require(principal);
        if (me.isAdmin()) {
            redirect.addFlashAttribute("error", messages.get(ADMIN_CANT_DELETE));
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
            redirect.addFlashAttribute("error", messages.get(ADMIN_CANT_DELETE));
            return "redirect:/my/profile";
        }
        if (password.length() > InputLimits.CURRENT_PASSWORD_MAX || !encoder.matches(password, me.getPasswordHash())) {
            model.addAttribute("passwordError", messages.get("deleteAccount.wrongPassword"));
            return deletePage(me, model);
        }
        accountDeletion.deleteOwnAccount(me);
        new SecurityContextLogoutHandler().logout(request, response, authentication);
        return "redirect:/?deleted";
    }
}
