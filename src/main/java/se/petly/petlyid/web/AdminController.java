package se.petly.petlyid.web;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import se.petly.petlyid.archive.ArchiveService;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetRepository;
import se.petly.petlyid.pet.PetService;
import se.petly.petlyid.pet.PetStatus;
import se.petly.petlyid.pet.QrCodeService;
import se.petly.petlyid.security.CurrentUser;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;
import se.petly.petlyid.user.UserAdminService;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Everything under /admin is admin-only (enforced in SecurityConfig). */
@Controller
@RequestMapping("/admin")
public class AdminController {

    private static final int MAX_TAGS_PER_BATCH = 500;

    private final PetService petService;
    private final PetRepository pets;
    private final AppUserRepository users;
    private final UserAdminService userAdmin;
    private final QrCodeService qr;
    private final ArchiveService archive;
    private final CurrentUser currentUser;
    private final Messages messages;
    private final String baseUrl;

    public AdminController(PetService petService, PetRepository pets, AppUserRepository users,
                           UserAdminService userAdmin, QrCodeService qr, ArchiveService archive,
                           CurrentUser currentUser, Messages messages,
                           @Value("${app.base-url}") String baseUrl) {
        this.petService = petService;
        this.pets = pets;
        this.users = users;
        this.userAdmin = userAdmin;
        this.qr = qr;
        this.archive = archive;
        this.currentUser = currentUser;
        this.messages = messages;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
    }

    /**
     * The admin page. The tag list can be narrowed to linked tags (claimed by an owner) or
     * unlinked ones with ?show=linked or ?show=unlinked; anything else shows every tag.
     */
    @GetMapping
    public String dashboard(@RequestParam(required = false) String show,
                            @AuthenticationPrincipal UserDetails principal, Model model) {
        List<Pet> all = pets.findByStatusOrderByCodeAsc(PetStatus.ACTIVE);
        long linked = all.stream().filter(p -> p.getOwner() != null).count();
        String filter = "linked".equals(show) || "unlinked".equals(show) ? show : "all";
        List<Pet> shown = switch (filter) {
            case "linked" -> all.stream().filter(p -> p.getOwner() != null).toList();
            case "unlinked" -> all.stream().filter(p -> p.getOwner() == null).toList();
            default -> all;
        };
        model.addAttribute("me", currentUser.require(principal));
        model.addAttribute("pets", shown);
        model.addAttribute("tagFilter", filter);
        model.addAttribute("tagCountAll", all.size());
        model.addAttribute("tagCountLinked", linked);
        model.addAttribute("tagCountUnlinked", all.size() - linked);
        model.addAttribute("userCount", users.findByEnabledTrueOrderByEmailAsc().size());
        model.addAttribute("baseUrl", baseUrl);
        return "admin";
    }

    // ---------- tags ----------

    @PostMapping("/tags/generate")
    public String generate(@RequestParam int count, RedirectAttributes redirect) {
        if (count < 1 || count > MAX_TAGS_PER_BATCH) {
            redirect.addFlashAttribute("error", messages.get("flash.tagCountRange", MAX_TAGS_PER_BATCH));
        } else {
            try {
                petService.generate(count);
                redirect.addFlashAttribute("message", messages.get("flash.tagsCreated", count));
            } catch (DataIntegrityViolationException e) {
                // A generated code already existed; nothing was saved
                redirect.addFlashAttribute("error", messages.get("flash.tagsFailed"));
            }
        }
        return "redirect:/admin";
    }

    /**
     * Confirm page shown before Unlink. Nothing changes here. The version the admin page
     * showed is passed on to the form, so a change made since then is still refused on POST.
     */
    @GetMapping("/tags/{code}/release")
    public String confirmRelease(@PathVariable String code, @RequestParam Long version,
                                 Model model, RedirectAttributes redirect) {
        return confirmPage(code, version, true, model, redirect);
    }

    /** Confirm page shown before Retire. Works like confirmRelease. */
    @GetMapping("/tags/{code}/retire")
    public String confirmRetire(@PathVariable String code, @RequestParam Long version,
                                Model model, RedirectAttributes redirect) {
        return confirmPage(code, version, false, model, redirect);
    }

    private String confirmPage(String code, Long version, boolean unlink,
                               Model model, RedirectAttributes redirect) {
        Pet pet = petService.get(code);
        if (pet.isRetired()) {
            redirect.addFlashAttribute("error", messages.get("flash.tagAlreadyRetired", pet.getCode()));
            return "redirect:/admin";
        }
        if (!pet.getVersion().equals(version)) {
            // Changed since the admin page was shown: say so now instead of after Confirm
            redirect.addFlashAttribute("error", messages.get(OwnerController.STALE_MESSAGE));
            return "redirect:/admin";
        }
        if (unlink && pet.getOwner() == null) {
            redirect.addFlashAttribute("error", messages.get("flash.tagNotLinked", pet.getCode()));
            return "redirect:/admin";
        }
        model.addAttribute("pet", pet);
        model.addAttribute("version", version);
        model.addAttribute("unlink", unlink);
        return "confirm-tag";
    }

    @PostMapping("/tags/{code}/release")
    public String release(@PathVariable String code, @RequestParam Long version,
                          RedirectAttributes redirect) {
        try {
            petService.release(code, version);
            redirect.addFlashAttribute("message", messages.get("flash.tagReleased", code));
        } catch (OptimisticLockingFailureException e) {
            redirect.addFlashAttribute("error", messages.get(OwnerController.STALE_MESSAGE));
        }
        return "redirect:/admin";
    }

    @PostMapping("/tags/{code}/retire")
    public String retireTag(@PathVariable String code, @RequestParam Long version,
                            RedirectAttributes redirect) {
        try {
            petService.retire(code, version);
            redirect.addFlashAttribute("message", messages.get("flash.tagRetired", code));
        } catch (OptimisticLockingFailureException e) {
            redirect.addFlashAttribute("error", messages.get(OwnerController.STALE_MESSAGE));
        }
        return "redirect:/admin";
    }

    @GetMapping(value = "/tags/{code}/qr.png", produces = MediaType.IMAGE_PNG_VALUE)
    @ResponseBody
    public byte[] qrImage(@PathVariable String code) {
        Pet pet = petService.get(code);
        return qr.png(baseUrl + "/t/" + pet.getCode(), 400);
    }

    /**
     * Excel file for the label printer app (e.g. Katasymbol): one row per tag that
     * isn't activated yet. Use the "url" column as the QR code's content.
     */
    @GetMapping("/tags/export.xlsx")
    public ResponseEntity<byte[]> exportForPrinter() throws IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Tags");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("code");
            header.createCell(1).setCellValue("url");

            int rowIndex = 1;
            for (Pet pet : pets.findByOwnerIsNullAndStatusOrderByCodeAsc(PetStatus.ACTIVE)) {
                Row row = sheet.createRow(rowIndex++);
                row.createCell(0).setCellValue(pet.getCode());
                row.createCell(1).setCellValue(baseUrl + "/t/" + pet.getCode());
            }
            sheet.setColumnWidth(0, 14 * 256);
            sheet.setColumnWidth(1, 50 * 256);

            workbook.write(out);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"petly-tags.xlsx\"")
                    .contentType(MediaType.parseMediaType(
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .body(out.toByteArray());
        }
    }

    /**
     * Static read-only copy of every tag page, as a zip for the petlyid.github.io repo
     * (replaces the redirect if the app is shut down). Also a backup. Streamed straight
     * to the browser, so it isn't built in memory first.
     */
    @GetMapping("/archive.zip")
    public void exportArchive(HttpServletResponse response) throws IOException {
        String date = LocalDate.now(ZoneId.of("Europe/Stockholm")).toString();
        response.setContentType("application/zip");
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"petly-archive-" + date + ".zip\"");
        archive.writeArchive(response.getOutputStream());
    }

    /** Printable sheet with QR codes for all tags that aren't activated yet. */
    @GetMapping("/print")
    public String print(Model model) {
        model.addAttribute("pets", pets.findByOwnerIsNullAndStatusOrderByCodeAsc(PetStatus.ACTIVE));
        model.addAttribute("baseUrl", baseUrl);
        return "print";
    }

    // ---------- users ----------

    /**
     * The users page, one step in from Admin. Search matches any part of the email,
     * ignoring case; the role filter shows only admins or only owners.
     */
    @GetMapping("/users")
    public String usersPage(@RequestParam(required = false) String q,
                            @RequestParam(required = false) Role role,
                            @AuthenticationPrincipal UserDetails principal, Model model) {
        String search = q == null ? "" : InputLimits.cut(q.strip(), InputLimits.EMAIL);
        String needle = search.toLowerCase(Locale.ROOT);
        List<AppUser> all = users.findByEnabledTrueOrderByEmailAsc();
        List<AppUser> shown = all.stream()
                .filter(u -> needle.isEmpty() || u.getEmail().toLowerCase(Locale.ROOT).contains(needle))
                .filter(u -> role == null || u.getRole() == role)
                .toList();
        model.addAttribute("me", currentUser.require(principal));
        model.addAttribute("users", shown);
        model.addAttribute("total", all.size());
        model.addAttribute("q", search);
        model.addAttribute("roleFilter", role);
        model.addAttribute("filtered", !search.isEmpty() || role != null);
        model.addAttribute("roles", Role.values());
        return "admin-users";
    }

    @PostMapping("/users/{id}/role")
    public String changeRole(@PathVariable UUID id, @RequestParam Role role, @RequestParam Long version,
                             @AuthenticationPrincipal UserDetails principal, RedirectAttributes redirect) {
        AppUser me = currentUser.require(principal);
        try {
            userAdmin.changeRole(id, role, version, me);
            redirect.addFlashAttribute("message", messages.get("flash.roleUpdated"));
        } catch (OptimisticLockingFailureException e) {
            redirect.addFlashAttribute("error", messages.get(OwnerController.STALE_MESSAGE));
        }
        return "redirect:/admin/users";
    }

    /**
     * Confirm page shown before Remove. Nothing changes here. Names the user and the tags
     * that will be unlinked. The version the admin page showed is passed on to the form,
     * so a change made since then is still refused on POST.
     */
    @GetMapping("/users/{id}/disable")
    public String confirmDisableUser(@PathVariable UUID id, @RequestParam Long version,
                                     @AuthenticationPrincipal UserDetails principal,
                                     Model model, RedirectAttributes redirect) {
        AppUser user = users.findByPublicId(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if (user.getId().equals(currentUser.require(principal).getId())) {
            redirect.addFlashAttribute("error", messages.get("flash.cantRemoveSelf"));
            return "redirect:/admin/users";
        }
        if (!user.isEnabled()) {
            redirect.addFlashAttribute("error", messages.get("flash.userAlreadyRemoved", user.getEmail()));
            return "redirect:/admin/users";
        }
        if (!user.getVersion().equals(version)) {
            // Changed since the admin page was shown: say so now instead of after Confirm
            redirect.addFlashAttribute("error", messages.get(OwnerController.STALE_MESSAGE));
            return "redirect:/admin/users";
        }
        model.addAttribute("user", user);
        model.addAttribute("pets", pets.findByOwnerOrderByPetNameAsc(user));
        model.addAttribute("version", version);
        return "confirm-user";
    }

    @PostMapping("/users/{id}/disable")
    public String disableUser(@PathVariable UUID id, @RequestParam Long version,
                              @AuthenticationPrincipal UserDetails principal, RedirectAttributes redirect) {
        try {
            userAdmin.disable(id, version, currentUser.require(principal));
            redirect.addFlashAttribute("message", messages.get("flash.userRemoved"));
        } catch (OptimisticLockingFailureException e) {
            redirect.addFlashAttribute("error", messages.get(OwnerController.STALE_MESSAGE));
        }
        return "redirect:/admin/users";
    }

    /**
     * Confirm page shown before Reset password. Nothing changes here. Works like the
     * Remove confirm page: the version the admin page showed is passed on to the form.
     */
    @GetMapping("/users/{id}/reset-password")
    public String confirmResetPassword(@PathVariable UUID id, @RequestParam Long version,
                                       @AuthenticationPrincipal UserDetails principal,
                                       Model model, RedirectAttributes redirect) {
        AppUser user = users.findByPublicId(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if (user.getId().equals(currentUser.require(principal).getId())) {
            redirect.addFlashAttribute("error", messages.get("flash.resetOwnPassword"));
            return "redirect:/admin/users";
        }
        if (!user.isEnabled()) {
            redirect.addFlashAttribute("error", messages.get("flash.userHasBeenRemoved", user.getEmail()));
            return "redirect:/admin/users";
        }
        if (!user.getVersion().equals(version)) {
            redirect.addFlashAttribute("error", messages.get(OwnerController.STALE_MESSAGE));
            return "redirect:/admin/users";
        }
        model.addAttribute("user", user);
        model.addAttribute("version", version);
        return "confirm-reset-password";
    }

    /**
     * Sets a temporary password and shows it once. It goes to the next page as a flash
     * attribute, so it is gone if that page is reloaded or opened again.
     */
    @PostMapping("/users/{id}/reset-password")
    public String resetPassword(@PathVariable UUID id, @RequestParam Long version,
                                @AuthenticationPrincipal UserDetails principal, RedirectAttributes redirect) {
        try {
            String temporary = userAdmin.resetPassword(id, version, currentUser.require(principal));
            redirect.addFlashAttribute("temporaryPassword", temporary);
            redirect.addFlashAttribute("resetEmail", users.findByPublicId(id).map(AppUser::getEmail).orElse(""));
            return "redirect:/admin/users/reset-password/done";
        } catch (OptimisticLockingFailureException e) {
            redirect.addFlashAttribute("error", messages.get(OwnerController.STALE_MESSAGE));
            return "redirect:/admin/users";
        }
    }

    @GetMapping("/users/reset-password/done")
    public String resetPasswordDone(Model model, HttpServletResponse response) {
        if (!model.containsAttribute("temporaryPassword")) {
            // Reloaded or opened again: the password is only shown once
            return "redirect:/admin/users";
        }
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        return "reset-password-done";
    }
}
