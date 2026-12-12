package se.petly.petlyid.pet;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import se.petly.petlyid.user.AppUser;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * All rules about who may do what with a tag live here, so they apply no matter
 * which page or button is used.
 */
@Service
@Transactional
public class PetService {

    /** No I, O, 0 or 1, so printed codes can't be misread. */
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 8;
    private static final String RETIRED_MESSAGE = "This tag is no longer in use";

    private final PetRepository pets;
    private final PetPhotoRepository photos;
    private final PhotoProcessor photoProcessor;
    private final SecureRandom random = new SecureRandom();

    public PetService(PetRepository pets, PetPhotoRepository photos, PhotoProcessor photoProcessor) {
        this.pets = pets;
        this.photos = photos;
        this.photoProcessor = photoProcessor;
    }

    public static String normalize(String code) {
        return code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
    }

    @Transactional(readOnly = true)
    public Pet get(String code) {
        return pets.findById(normalize(code))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tag not found"));
    }

    /** Owners may edit their own pets; admins may edit every pet. */
    public boolean canEdit(Pet pet, AppUser user) {
        if (user == null) return false;
        if (user.isAdmin()) return true;
        return pet.getOwner() != null && pet.getOwner().getId().equals(user.getId());
    }

    public Pet getEditable(String code, AppUser user) {
        Pet pet = get(code);
        if (pet.isRetired()) {
            throw new ResponseStatusException(HttpStatus.GONE, RETIRED_MESSAGE);
        }
        if (!canEdit(pet, user)) {
            throw new AccessDeniedException("You can only edit your own pets");
        }
        return pet;
    }

    /** Throws OptimisticLockingFailureException if someone saved the pet after the form was shown. */
    public void update(String code, AppUser user, PetForm form) {
        Pet pet = getEditable(code, user);
        checkVersion(form.getVersion(), pet.getVersion());
        form.applyTo(pet); // saved automatically when the transaction ends
    }

    // ---------- the pet's photo ----------

    /**
     * Shrinks the upload, strips its EXIF data (PhotoProcessor) and stores it as the tag's photo,
     * replacing any earlier one. Throws InvalidPhotoException if the file isn't a usable picture.
     */
    public void setPhoto(String code, AppUser user, byte[] upload) {
        Pet pet = getEditable(code, user);
        byte[] jpeg = photoProcessor.toStoredJpeg(upload);
        PetPhoto photo = photos.findById(pet.getCode()).orElseGet(() -> new PetPhoto(pet.getCode()));
        photo.replace(jpeg);
        photos.save(photo);
        pet.touch(); // the tag page's "updated" date
    }

    public void removePhoto(String code, AppUser user) {
        Pet pet = getEditable(code, user);
        if (photos.existsById(pet.getCode())) {
            photos.deleteById(pet.getCode());
            pet.touch();
        }
    }

    /** The upload time of the tag's photo, if it has one (used to build a cache-safe photo URL). */
    @Transactional(readOnly = true)
    public Optional<Instant> photoUploadedAt(Pet pet) {
        return photos.findUploadedAt(pet.getCode());
    }

    /** The photo a visitor may see: only for activated tags in use, the same rule as the tag page. */
    @Transactional(readOnly = true)
    public PetPhoto getPublicPhoto(String code) {
        Pet pet = get(code);
        if (pet.isRetired() || !pet.isClaimed()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No photo");
        }
        return photos.findById(pet.getCode())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No photo"));
    }

    /**
     * Whoever has the physical tag activates it by linking it to their account.
     * The check and the write happen in one UPDATE, so if two people claim at the
     * same moment only one can win.
     */
    public Pet claim(String code, AppUser user) {
        String normalized = normalize(code);
        int claimed = pets.claimIfUnowned(normalized, user, Instant.now());
        Pet pet = get(normalized); // 404 if the tag doesn't exist
        if (pet.isRetired()) {
            throw new ResponseStatusException(HttpStatus.GONE, RETIRED_MESSAGE);
        }
        if (claimed == 0 && !pet.getOwner().getId().equals(user.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This tag is already activated by someone else");
        }
        return pet;
    }

    /**
     * Activates the tag for this user and gives the pet its name and species, in one
     * transaction: if the tag turns out to be taken, nothing is saved.
     */
    public Pet claimAsNewPet(String code, AppUser user, NewPetForm form) {
        boolean wasFree = !get(code).isClaimed();
        Pet pet = claim(code, user); // throws if someone else got it first
        if (wasFree) { // a second press of the button must not rename a pet already set up
            pet.setPetName(form.getPetName().trim());
            pet.setSpecies(form.getSpecies());
        }
        return pet; // saved automatically when the transaction ends
    }

    // ---------- admin only (checked by SecurityConfig for /admin/**) ----------

    /**
     * Creates new, unclaimed tags. If a code already exists, the primary key rejects it
     * (DataIntegrityViolationException) and the whole batch is rolled back.
     */
    public List<Pet> generate(int count) {
        List<Pet> created = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            // flush now, so a duplicate fails here as a DataIntegrityViolationException
            created.add(pets.saveAndFlush(new Pet(newUniqueCode())));
        }
        return created;
    }

    /**
     * Unlinks the tag and clears the old owner's pet and contact details and photo, so the
     * next owner never sees them. Throws OptimisticLockingFailureException if the tag changed
     * since the admin page was shown.
     */
    public void release(String code, Long version) {
        Pet pet = get(code);
        checkVersion(version, pet.getVersion());
        pet.eraseOwnerData();
        photos.deleteById(pet.getCode());
    }

    /**
     * Takes a tag out of use. It is never deleted: scanning it shows "no longer in use"
     * and its code can't be created again.
     * Throws OptimisticLockingFailureException if the tag changed since the admin page was shown.
     */
    public void retire(String code, Long version) {
        Pet pet = get(code);
        checkVersion(version, pet.getVersion());
        pet.retire();
        photos.deleteById(pet.getCode());
    }

    /**
     * The version sent back by the form must match the database. @Version alone only
     * catches changes during this request; this also catches changes made while the
     * page was open.
     */
    private static void checkVersion(Long fromForm, Long current) {
        if (!Objects.equals(fromForm, current)) {
            throw new OptimisticLockingFailureException("Stale version " + fromForm + ", current is " + current);
        }
    }

    private String newUniqueCode() {
        String code;
        do {
            StringBuilder sb = new StringBuilder(CODE_LENGTH);
            for (int i = 0; i < CODE_LENGTH; i++) {
                sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
            }
            code = sb.toString();
        } while (pets.existsById(code));
        return code;
    }
}
