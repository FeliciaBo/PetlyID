package se.petly.petlyid.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.security.web.savedrequest.RequestCache;
import org.springframework.security.web.savedrequest.SavedRequest;
import se.petly.petlyid.language.LanguageLoginHandler;
import se.petly.petlyid.security.SignIn;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetPhoto;
import se.petly.petlyid.pet.PetService;
import se.petly.petlyid.pet.QrCodeService;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pages anyone can open without logging in. */
@Controller
public class PublicController {

    private final PetService petService;
    private final AppUserRepository users;
    private final PasswordEncoder encoder;
    private final SignIn signIn;
    private final LanguageLoginHandler language;
    /** Where Spring Security keeps the page someone wanted before it sent them to log in. */
    private final RequestCache requestCache = new HttpSessionRequestCache();
    private final String privacyName;
    private final String privacyEmail;
    /** Days a removed user is kept before deletion, shown on the privacy page. */
    private final long removedUserDays;
    /** The start page's QR code. It never changes while the app runs, so it is made once. */
    private final QrCodeService.Svg homeQr;

    public PublicController(PetService petService, AppUserRepository users, PasswordEncoder encoder,
                            SignIn signIn, LanguageLoginHandler language, QrCodeService qr,
                            @Value("${app.base-url}") String baseUrl,
                            @Value("${app.privacy.name:}") String privacyName,
                            @Value("${app.privacy.email:}") String privacyEmail,
                            @Value("${app.retention.removed-user-days:30}") long removedUserDays) {
        this.petService = petService;
        this.users = users;
        this.encoder = encoder;
        this.signIn = signIn;
        this.language = language;
        this.privacyName = privacyName.isBlank() ? null : privacyName.trim();
        this.privacyEmail = privacyEmail.isBlank() ? null : privacyEmail.trim();
        this.removedUserDays = removedUserDays;
        // the site's public address (BASE_URL), so scanning it opens this same start page
        this.homeQr = qr.svg(baseUrl.replaceAll("/+$", "") + "/");
    }

    /** The start page. Someone who is already logged in goes straight to their pets. */
    @GetMapping("/")
    public String home(Authentication auth, Model model) {
        if (isLoggedIn(auth)) {
            return "redirect:/my/pets";
        }
        model.addAttribute("qr", homeQr);
        return "index";
    }

    /**
     * How Petly ID handles personal data (GDPR). Who runs the service and the contact
     * address come from PRIVACY_NAME and PRIVACY_EMAIL; the page still works without them.
     */
    @GetMapping("/privacy")
    public String privacy(Model model) {
        model.addAttribute("privacyName", privacyName);
        model.addAttribute("privacyEmail", privacyEmail);
        model.addAttribute("removedUserDays", removedUserDays);
        return "privacy";
    }

    /** The page the QR code opens. */
    @GetMapping("/t/{code}")
    public String tag(@PathVariable String code, Model model) {
        Pet pet = petService.get(code);
        model.addAttribute("pet", pet);
        // null when there is no photo: the page then shows the species cartoon
        model.addAttribute("photoVersion",
                petService.photoUploadedAt(pet).map(Instant::toEpochMilli).orElse(null));
        return tagView(pet);
    }

    /**
     * The pet's photo, for the tag page. Only shown for activated tags in use, like the page.
     * Always a JPEG we made ourselves (PhotoProcessor), never the original upload.
     * The page adds ?v=upload time, so a new photo gets a new URL and caching is safe.
     */
    @GetMapping("/t/{code}/photo.jpg")
    public ResponseEntity<byte[]> photo(@PathVariable String code) {
        PetPhoto photo = petService.getPublicPhoto(code);
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_JPEG)
                .cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePublic())
                .body(photo.getContent());
    }

    /**
     * "Activate the tag" on a new tag's page. Visitors choose "Create an account" or "Log in";
     * someone already logged in goes straight on to naming the pet.
     */
    @GetMapping("/t/{code}/setup")
    public String tagSetup(@PathVariable String code, Authentication auth, Model model) {
        Pet pet = petService.get(code);
        if (pet.isRetired() || pet.isClaimed()) {
            return "redirect:/t/" + pet.getCode(); // nothing to set up here
        }
        if (isLoggedIn(auth)) {
            return "redirect:/my/claim/" + pet.getCode();
        }
        model.addAttribute("tag", pet.getCode());
        return "tag-setup";
    }

    /** Which template shows a scanned tag. Also used by the static archive, so both always match. */
    public static String tagView(Pet pet) {
        if (pet.isRetired()) {
            return "tag-retired"; // never 404: the QR code is printed and someone scanned it
        }
        return pet.isClaimed() ? "tag" : "tag-unclaimed";
    }

    /**
     * When the visitor was on their way to activate a tag ("I already have an account" on a
     * scanned tag's page), the page says so, and its "Create an account" link carries the
     * tag on, so a new owner doesn't lose it.
     */
    @GetMapping("/login")
    public String login(Authentication auth, HttpServletRequest request, HttpServletResponse response,
                        Model model) {
        if (isLoggedIn(auth)) {
            return "redirect:/my/pets";
        }
        model.addAttribute("tag", tagBeingActivated(request, response));
        return "login";
    }

    /** The code in /my/claim/CODE, if that is the page that sent them to log in. */
    private String tagBeingActivated(HttpServletRequest request, HttpServletResponse response) {
        SavedRequest saved = requestCache.getRequest(request, response);
        if (saved == null) {
            return null;
        }
        Matcher m = CLAIM_URL.matcher(saved.getRedirectUrl());
        return m.find() ? tagCode(m.group(1)) : null;
    }

    private static final Pattern CLAIM_URL = Pattern.compile("/my/claim/([A-Za-z0-9]+)(?:[?#].*)?$");

    private static boolean isLoggedIn(Authentication auth) {
        return auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken);
    }

    @GetMapping("/register")
    public String registerForm(@RequestParam(required = false) String tag, Model model) {
        RegisterForm form = new RegisterForm();
        form.setTag(tagCode(tag));
        model.addAttribute("form", form);
        return "register";
    }

    /**
     * A tag code from a link, or null. Only the shape of a code is let through (8 letters and
     * digits), so it can't be used to send anyone to another site after registering.
     */
    static String tagCode(String tag) {
        String code = PetService.normalize(tag);
        return code.matches("[A-Z0-9]{8}") ? code : null;
    }

    /** Keys in messages.properties; th:errors on the page shows the text. */
    private static final String EMAIL_TAKEN = "error.email.taken";

    /**
     * Anyone can create an owner account. Admins are only made by other admins.
     * The new owner is logged in at once and goes on with what they came for: activating the
     * tag they scanned, else My pets.
     */
    @PostMapping("/register")
    public String register(@Valid @ModelAttribute("form") RegisterForm form, BindingResult result,
                           HttpServletRequest request, HttpServletResponse response) {
        form.setTag(tagCode(form.getTag()));
        if (!Objects.equals(form.getPassword(), form.getConfirmPassword())) {
            result.rejectValue("confirmPassword", "error.password.mismatch");
        }
        if (!result.hasFieldErrors("password") && InputLimits.passwordTooLong(form.getPassword())) {
            result.rejectValue("password", "error.password.tooLong");
        }
        if (!result.hasFieldErrors("email") && form.getEmail() != null && users.existsByEmailIgnoreCase(form.getEmail().trim())) {
            result.rejectValue("email", EMAIL_TAKEN);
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
            result.rejectValue("email", EMAIL_TAKEN);
            return "register";
        }
        signIn.newAccount(email, request, response);
        language.applyLanguage(request, response, email);
        return "redirect:" + afterRegister(form.getTag(), request, response);
    }

    /** The tag they came to activate, else the page the login form would have gone back to. */
    private String afterRegister(String tag, HttpServletRequest request, HttpServletResponse response) {
        if (tag != null) {
            requestCache.removeRequest(request, response);
            return "/my/claim/" + tag;
        }
        SavedRequest saved = requestCache.getRequest(request, response);
        if (saved != null) {
            requestCache.removeRequest(request, response);
            return saved.getRedirectUrl(); // a page on this site that sent them to log in
        }
        return "/my/pets";
    }
}
