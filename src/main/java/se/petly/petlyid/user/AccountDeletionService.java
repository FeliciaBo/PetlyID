package se.petly.petlyid.user;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetPhotoRepository;
import se.petly.petlyid.pet.PetRepository;
import se.petly.petlyid.security.LoginAttemptRepository;

import java.util.Locale;

/**
 * An owner deletes their own account from the Profile page (GDPR right to erasure).
 *
 * Unlike admin "Remove user" (UserAdminService.disable), which only disables the account,
 * this really erases the person's data:
 *   - the user row (email, password hash, join date) is deleted
 *   - their login attempts (email + time) are deleted
 *   - on each of their tags, the photo is deleted and every pet and contact field is cleared
 * The tags themselves stay ACTIVE but unlinked, so the physical tag can be activated again,
 * and nobody who activates it later sees anything from the old owner.
 *
 * Admins can't delete themselves here, so there is always at least one admin.
 */
@Service
@Transactional
public class AccountDeletionService {

    private final AppUserRepository users;
    private final PetRepository pets;
    private final PetPhotoRepository photos;
    private final LoginAttemptRepository loginAttempts;

    public AccountDeletionService(AppUserRepository users, PetRepository pets,
                                  PetPhotoRepository photos, LoginAttemptRepository loginAttempts) {
        this.users = users;
        this.pets = pets;
        this.photos = photos;
        this.loginAttempts = loginAttempts;
    }

    public void deleteOwnAccount(AppUser me) {
        if (me.isAdmin()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Admins can't delete their own account. Ask another admin to make you an owner first.");
        }
        for (Pet pet : pets.findByOwnerOrderByPetNameAsc(me)) {
            if (photos.existsById(pet.getCode())) {
                photos.deleteById(pet.getCode());
            }
            pet.eraseOwnerData();
        }
        // flush now, so no pet row points at the user when it is deleted
        pets.flush();
        loginAttempts.deleteByEmail(me.getEmail().toLowerCase(Locale.ROOT));
        users.delete(me);
    }
}
