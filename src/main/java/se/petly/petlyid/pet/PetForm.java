package se.petly.petlyid.pet;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import se.petly.petlyid.web.InputLimits;

/** What an owner (or admin) can change on a pet. Add a field here, in Pet, in the
 *  database (new Flyway file) and in the templates to show/edit it. */
public class PetForm {

    @NotBlank(message = "{error.petName.required}")
    @Size(max = InputLimits.PET_NAME, message = "{error.tooLong}")
    private String petName;

    /** Null means "not chosen". An unknown value fails binding and shows a form error. */
    private Species species;

    /** One of the set backgrounds. Null keeps the default; an unknown value fails binding. */
    private PictureBackground background;

    @Size(max = InputLimits.BREED, message = "{error.tooLong}")
    private String breed;

    @Size(max = InputLimits.DESCRIPTION, message = "{error.tooLong}")
    private String description;

    @Size(max = InputLimits.CONTACT_NAME, message = "{error.tooLong}")
    private String contactName;

    @Size(max = InputLimits.PHONE, message = "{error.tooLong}")
    private String contactPhone;

    @Email(message = "{error.email.invalid}")
    @Size(max = InputLimits.EMAIL, message = "{error.tooLong}")
    private String contactEmail;

    /** Optional: the owner's home address. */
    @Size(max = InputLimits.ADDRESS, message = "{error.tooLong}")
    private String contactAddress;

    /** "Show on the tag page" checkboxes. An unticked box sends nothing, which binds as false. */
    private boolean showContactName;
    private boolean showContactPhone;
    private boolean showContactEmail;
    private boolean showContactAddress;

    /** The pet's version when the form was shown; sent back in a hidden field. */
    private Long version;

    public static PetForm from(Pet pet) {
        PetForm f = new PetForm();
        f.version = pet.getVersion();
        f.petName = pet.getPetName();
        f.species = pet.getSpecies();
        f.background = pet.getBackground();
        f.breed = pet.getBreed();
        f.description = pet.getDescription();
        f.contactName = pet.getContactName();
        f.contactPhone = pet.getContactPhone();
        f.contactEmail = pet.getContactEmail();
        f.showContactName = pet.isShowContactName();
        f.showContactPhone = pet.isShowContactPhone();
        f.showContactEmail = pet.isShowContactEmail();
        f.contactAddress = pet.getContactAddress();
        f.showContactAddress = pet.isShowContactAddress();
        return f;
    }

    public void applyTo(Pet pet) {
        pet.setPetName(clean(petName));
        pet.setSpecies(species);
        pet.setBackground(background);
        pet.setBreed(clean(breed));
        pet.setDescription(clean(description));
        pet.setContactName(clean(contactName));
        pet.setContactPhone(clean(contactPhone));
        pet.setContactEmail(clean(contactEmail));
        pet.setShowContactName(showContactName);
        pet.setShowContactPhone(showContactPhone);
        pet.setShowContactEmail(showContactEmail);
        pet.setContactAddress(clean(contactAddress));
        pet.setShowContactAddress(showContactAddress);
    }

    private static String clean(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }
    public String getPetName() { return petName; }
    public void setPetName(String petName) { this.petName = petName; }
    public Species getSpecies() { return species; }
    public void setSpecies(Species species) { this.species = species; }
    public PictureBackground getBackground() { return background; }
    public void setBackground(PictureBackground background) { this.background = background; }
    public String getBreed() { return breed; }
    public void setBreed(String breed) { this.breed = breed; }
    public String getDescription() { return description; }
    /** Browsers send a line break as two characters (\r\n) but count it as one for maxlength,
     *  so text that fit in the box could fail the length check. Store plain \n instead. */
    public void setDescription(String description) {
        this.description = description == null ? null : description.replace("\r\n", "\n");
    }
    public String getContactName() { return contactName; }
    public void setContactName(String contactName) { this.contactName = contactName; }
    public String getContactPhone() { return contactPhone; }
    public void setContactPhone(String contactPhone) { this.contactPhone = contactPhone; }
    public String getContactEmail() { return contactEmail; }
    public void setContactEmail(String contactEmail) { this.contactEmail = contactEmail; }
    public boolean isShowContactName() { return showContactName; }
    public void setShowContactName(boolean showContactName) { this.showContactName = showContactName; }
    public boolean isShowContactPhone() { return showContactPhone; }
    public void setShowContactPhone(boolean showContactPhone) { this.showContactPhone = showContactPhone; }
    public boolean isShowContactEmail() { return showContactEmail; }
    public void setShowContactEmail(boolean showContactEmail) { this.showContactEmail = showContactEmail; }

    public String getContactAddress() { return contactAddress; }
    public void setContactAddress(String contactAddress) { this.contactAddress = contactAddress; }
    public boolean isShowContactAddress() { return showContactAddress; }
    public void setShowContactAddress(boolean showContactAddress) { this.showContactAddress = showContactAddress; }

    /** A phone number or an email is required, so the owner can be reached. The rest is optional. */
    @AssertTrue(message = "{error.contact.required}")
    public boolean isPhoneOrEmailGiven() {
        return clean(contactPhone) != null || clean(contactEmail) != null;
    }

    /** Contact details were entered, but none that lets a finder reach the owner is shown. */
    public boolean isNoContactShown() {
        boolean anyEntered = clean(contactPhone) != null || clean(contactEmail) != null;
        boolean anyShown = (showContactPhone && clean(contactPhone) != null)
                || (showContactEmail && clean(contactEmail) != null);
        return anyEntered && !anyShown;
    }
}
