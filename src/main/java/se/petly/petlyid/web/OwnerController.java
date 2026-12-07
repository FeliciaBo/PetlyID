package se.petly.petlyid.web;

import jakarta.validation.Valid;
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
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetForm;
import se.petly.petlyid.pet.PetRepository;
import se.petly.petlyid.pet.PetService;
import se.petly.petlyid.pet.Species;
import se.petly.petlyid.security.CurrentUser;
import se.petly.petlyid.user.AppUser;

/** Pages for logged-in owners (admins can use them too). */
@Controller
public class OwnerController {

    /** Shown when a form was based on an older version (also used by AdminController). */
    static final String STALE_MESSAGE = "Someone else changed this, reload the page and try again.";

    private final PetService petService;
    private final PetRepository pets;
    private final CurrentUser currentUser;

    public OwnerController(PetService petService, PetRepository pets, CurrentUser currentUser) {
        this.petService = petService;
        this.pets = pets;
        this.currentUser = currentUser;
    }

    @GetMapping("/my/pets")
    public String myPets(@AuthenticationPrincipal UserDetails principal, Model model) {
        AppUser me = currentUser.require(principal);
        model.addAttribute("me", me);
        model.addAttribute("pets", pets.findByOwnerOrderByPetNameAsc(me));
        return "my-pets";
    }

    // ---------- activating a new tag ----------

    @GetMapping("/my/claim/{code}")
    public String claimConfirm(@PathVariable String code,
                               @AuthenticationPrincipal UserDetails principal, Model model) {
        AppUser me = currentUser.require(principal);
        Pet pet = petService.get(code);
        if (pet.isRetired()) {
            return "redirect:/t/" + pet.getCode(); // shows "no longer in use"
        }
        if (pet.isClaimed() && pet.getOwner().getId().equals(me.getId())) {
            return "redirect:/pets/" + pet.getCode() + "/edit";
        }
        model.addAttribute("pet", pet);
        model.addAttribute("takenByOther", pet.isClaimed());
        return "claim";
    }

    @PostMapping("/my/claim/{code}")
    public String claim(@PathVariable String code, @AuthenticationPrincipal UserDetails principal,
                        RedirectAttributes redirect) {
        Pet pet = petService.claim(code, currentUser.require(principal));
        redirect.addFlashAttribute("message", "Tag activated! Now add your pet's details.");
        return "redirect:/pets/" + pet.getCode() + "/edit";
    }

    /** The species dropdown on the edit page. */
    @ModelAttribute("speciesOptions")
    public Species[] speciesOptions() {
        return Species.values();
    }

    // ---------- editing a pet (own pets for owners, any pet for admins) ----------

    @GetMapping("/pets/{code}/edit")
    public String editForm(@PathVariable String code,
                           @AuthenticationPrincipal UserDetails principal, Model model) {
        Pet pet = petService.getEditable(code, currentUser.require(principal));
        model.addAttribute("pet", pet);
        model.addAttribute("form", PetForm.from(pet));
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
            model.addAttribute("pet", pet);
            return "edit-pet";
        }
        try {
            petService.update(code, me, form);
        } catch (OptimisticLockingFailureException e) {
            // Keep what they typed on screen so they can copy it before reloading
            model.addAttribute("pet", pet);
            model.addAttribute("error", STALE_MESSAGE);
            return "edit-pet";
        }
        redirect.addFlashAttribute("message", "Saved ✓");
        return "redirect:/pets/" + pet.getCode() + "/edit";
    }
}
