package se.petly.petlyid.web;

import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import se.petly.petlyid.pet.InvalidPhotoException;
import se.petly.petlyid.pet.NewPetForm;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetForm;
import se.petly.petlyid.pet.PetRepository;
import se.petly.petlyid.pet.PetService;
import se.petly.petlyid.pet.PictureBackground;
import se.petly.petlyid.pet.Species;
import se.petly.petlyid.security.CurrentUser;
import se.petly.petlyid.user.AppUser;

import java.io.IOException;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Pages for logged-in owners (admins can use them too). */
@Controller
public class OwnerController {

    /** Shown when a form was based on an older version (also used by AdminController). */
    static final String STALE_MESSAGE = "flash.stale";

    private final PetService petService;
    private final PetRepository pets;
    private final CurrentUser currentUser;
    private final Messages messages;

    public OwnerController(PetService petService, PetRepository pets, CurrentUser currentUser, Messages messages) {
        this.petService = petService;
        this.pets = pets;
        this.currentUser = currentUser;
        this.messages = messages;
    }

    @GetMapping("/my/pets")
    public String myPets(@AuthenticationPrincipal UserDetails principal, Model model) {
        AppUser me = currentUser.require(principal);
        model.addAttribute("me", me);
        List<Pet> myPets = pets.findByOwnerOrderByPetNameAsc(me);
        model.addAttribute("pets", myPets);
        // Tag code -> photo version, for pets that have a photo (the others show their cartoon)
        Map<String, Long> photoVersions = new HashMap<>();
        for (Pet pet : myPets) {
            petService.photoUploadedAt(pet).ifPresent(at -> photoVersions.put(pet.getCode(), at.toEpochMilli()));
        }
        model.addAttribute("photoVersions", photoVersions);
        return "my-pets";
    }

    // ---------- activating a new tag ----------

    /**
     * "Add a pet" (the + on My pets): explains that each pet needs a tag, and takes the code
     * printed on it. A known code goes on to the normal activate step.
     *
     * Only admins get the field for typing a code. Owners scan the tag with the camera, and the
     * scanner sends {@code scanned=1} along with the code it read; a code sent without it is
     * refused for owners. (This keeps owners to the scanner on this page. It is not a hard lock:
     * the QR code itself is just the link /t/CODE, which leads to the same activate step.)
     */
    @GetMapping("/my/pets/add")
    public String addPet(@RequestParam(required = false) String code,
                         @RequestParam(required = false) String scanned,
                         @AuthenticationPrincipal UserDetails principal, Model model) {
        AppUser me = currentUser.require(principal);
        model.addAttribute("canTypeCode", me.isAdmin());
        String normalized = PetService.normalize(code);
        if (normalized.isEmpty()) {
            return "add-pet";
        }
        if (!me.isAdmin() && !"1".equals(scanned)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only admins can type a tag code");
        }
        if (normalized.length() > InputLimits.TAG_CODE || !pets.existsById(normalized)) {
            model.addAttribute("code", InputLimits.cut(code.trim(), InputLimits.TAG_CODE));
            model.addAttribute("codeError", messages.get("addPet.notFound"));
            return "add-pet";
        }
        return "redirect:/my/claim/" + normalized;
    }

    /**
     * The one step for a new tag: "What is your pet called?" with name and species, and the
     * button that activates the tag. Reached by scanning on the Add a pet page, or from a
     * scanned tag's page (via login or registration).
     */
    @GetMapping("/my/claim/{code}")
    public String claimForm(@PathVariable String code,
                            @AuthenticationPrincipal UserDetails principal, Model model) {
        AppUser me = currentUser.require(principal);
        Pet pet = petService.get(code);
        if (pet.isRetired()) {
            return "redirect:/t/" + pet.getCode(); // shows "no longer in use"
        }
        if (pet.isClaimed() && pet.getOwner().getId().equals(me.getId())) {
            return "redirect:/pets/" + pet.getCode() + "/edit";
        }
        model.addAttribute("form", new NewPetForm());
        return claimPage(pet, model);
    }

    private String claimPage(Pet pet, Model model) {
        model.addAttribute("pet", pet);
        model.addAttribute("takenByOther", pet.isClaimed());
        return "claim";
    }

    @PostMapping("/my/claim/{code}")
    public String claim(@PathVariable String code,
                        @Valid @ModelAttribute("form") NewPetForm form, BindingResult result,
                        @AuthenticationPrincipal UserDetails principal,
                        Model model, RedirectAttributes redirect) {
        AppUser me = currentUser.require(principal);
        if (result.hasErrors()) {
            Pet pet = petService.get(code);
            if (!pet.isClaimed() && !pet.isRetired()) {
                return claimPage(pet, model); // e.g. no name: ask again
            }
            // Taken or retired meanwhile: claim() says so (or it was already theirs)
            return "redirect:/pets/" + petService.claim(code, me).getCode() + "/edit";
        }
        Pet pet = petService.claimAsNewPet(code, me, form);
        return "redirect:/my/added/" + pet.getCode();
    }

    /** The big "done" screen after a new tag: add the rest of the details, or back to My pets. */
    @GetMapping("/my/added/{code}")
    public String added(@PathVariable String code, @AuthenticationPrincipal UserDetails principal, Model model) {
        Pet pet = petService.getEditable(code, currentUser.require(principal));
        String name = pet.getPetName() == null ? messages.get("editPet.yourPet") : pet.getPetName();
        model.addAttribute("pet", pet);
        model.addAttribute("heading", messages.get("added.heading", name));
        model.addAttribute("text", messages.get("added.text", name));
        model.addAttribute("primaryLabel", messages.get("added.addDetails"));
        model.addAttribute("primaryHref", "/pets/" + pet.getCode() + "/edit");
        model.addAttribute("secondaryLabel", messages.get("added.home"));
        model.addAttribute("secondaryHref", "/my/pets");
        return "success";
    }

    /** The species dropdown on the edit page. */
    @ModelAttribute("speciesOptions")
    public Species[] speciesOptions() {
        return Species.values();
    }

    /** The background choices on the edit page. */
    @ModelAttribute("backgroundOptions")
    public PictureBackground[] backgroundOptions() {
        return PictureBackground.values();
    }

    // ---------- editing a pet (own pets for owners, any pet for admins) ----------

    @GetMapping("/pets/{code}/edit")
    public String editForm(@PathVariable String code,
                           @AuthenticationPrincipal UserDetails principal, Model model) {
        Pet pet = petService.getEditable(code, currentUser.require(principal));
        model.addAttribute("form", PetForm.from(pet));
        return editPage(pet, model);
    }

    /** The edit page, with the pet and its current photo (if any). */
    private String editPage(Pet pet, Model model) {
        model.addAttribute("pet", pet);
        model.addAttribute("photoVersion",
                petService.photoUploadedAt(pet).map(Instant::toEpochMilli).orElse(null));
        model.addAttribute("maxUploadMb", MAX_UPLOAD_MB);
        return "edit-pet";
    }

    @PostMapping("/pets/{code}/edit")
    public String save(@PathVariable String code,
                       @Valid @ModelAttribute("form") PetForm form, BindingResult result,
                       @AuthenticationPrincipal UserDetails principal,
                       Model model, RedirectAttributes redirect) {
        AppUser me = currentUser.require(principal);
        Pet pet = petService.getEditable(code, me); // checks permission before anything else
        if (result.hasErrors()) {
            return editPage(pet, model);
        }
        try {
            petService.update(code, me, form);
        } catch (OptimisticLockingFailureException e) {
            // Keep what they typed on screen so they can copy it before reloading
            model.addAttribute("error", messages.get(STALE_MESSAGE));
            return editPage(pet, model);
        }
        redirect.addFlashAttribute("message", messages.get("flash.saved"));
        return "redirect:/pets/" + pet.getCode() + "/edit";
    }

    // ---------- the pet's photo (its own form, so a photo never needs the other fields) ----------

    /** Must match spring.servlet.multipart.max-file-size in application.properties. */
    public static final int MAX_UPLOAD_MB = 1;

    @PostMapping("/pets/{code}/photo")
    public String uploadPhoto(@PathVariable String code, @RequestParam("photo") MultipartFile file,
                              @AuthenticationPrincipal UserDetails principal,
                              RedirectAttributes redirect) throws IOException {
        Pet pet = petService.getEditable(code, currentUser.require(principal)); // permission first
        AppUser me = currentUser.require(principal);
        if (file.getSize() > MAX_UPLOAD_MB * 1024L * 1024L) {
            // Normally refused earlier by the multipart limit (PhotoUploadAdvice); this keeps the
            // rule in the app too, in case that setting is ever changed without this one.
            redirect.addFlashAttribute(PHOTO_ERROR, messages.get("photo.tooBig", MAX_UPLOAD_MB));
            return photoSection(pet.getCode());
        }
        byte[] upload = file.getBytes();
        try {
            try {
                petService.setPhoto(pet.getCode(), me, upload);
            } catch (OptimisticLockingFailureException | DataIntegrityViolationException e) {
                // Another upload for this pet finished at the same moment (e.g. the button was
                // pressed twice while a big photo was on its way). Each call is its own
                // transaction, so trying once more simply replaces that photo with this one.
                petService.setPhoto(pet.getCode(), me, upload);
            }
            redirect.addFlashAttribute(PHOTO_MESSAGE, messages.get("flash.photoSaved"));
        } catch (InvalidPhotoException e) {
            redirect.addFlashAttribute(PHOTO_ERROR, messages.get(e.getMessageKey()));
        }
        return photoSection(pet.getCode());
    }

    @PostMapping("/pets/{code}/photo/remove")
    public String removePhoto(@PathVariable String code, @AuthenticationPrincipal UserDetails principal,
                              RedirectAttributes redirect) {
        Pet pet = petService.getEditable(code, currentUser.require(principal));
        petService.removePhoto(pet.getCode(), currentUser.require(principal));
        redirect.addFlashAttribute(PHOTO_MESSAGE, messages.get("flash.photoRemoved"));
        return photoSection(pet.getCode());
    }

    /**
     * Photo messages are shown in the photo card, not at the top of the page, and the page
     * opens scrolled to that card: on a phone the top of the page is far away.
     */
    static final String PHOTO_MESSAGE = "photoMessage";
    static final String PHOTO_ERROR = "photoError";

    static String photoSection(String code) {
        return "redirect:/pets/" + code + "/edit#photo";
    }
}
