package se.petly.petlyid.pet;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import se.petly.petlyid.web.InputLimits;

/**
 * The first step of a new tag: the pet's name and species, sent with "Activate the tag".
 * Everything else (contact, photo, description) is added on the edit page right after.
 */
public class NewPetForm {

    @NotBlank(message = "{error.petName.required}")
    @Size(max = InputLimits.PET_NAME, message = "{error.tooLong}")
    private String petName;

    /** Null means "not chosen". An unknown value fails binding and shows a form error. */
    private Species species;

    public String getPetName() { return petName; }
    public void setPetName(String petName) { this.petName = petName; }
    public Species getSpecies() { return species; }
    public void setSpecies(Species species) { this.species = species; }
}
