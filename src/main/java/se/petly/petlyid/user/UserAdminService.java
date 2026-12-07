package se.petly.petlyid.user;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetPhotoRepository;
import se.petly.petlyid.pet.PetRepository;

import java.util.Objects;

/**
 * Admin actions on users. An admin can never change or remove their own account,
 * which guarantees there is always at least one admin left.
 */
@Service
@Transactional
public class UserAdminService {

    private final AppUserRepository users;
    private final PetRepository pets;
    private final PetPhotoRepository photos;

    public UserAdminService(AppUserRepository users, PetRepository pets, PetPhotoRepository photos) {
        this.users = users;
        this.pets = pets;
        this.photos = photos;
    }

    /** Throws OptimisticLockingFailureException if the user changed since the admin page was shown. */
    public void changeRole(Long userId, Role role, Long version, AppUser actingAdmin) {
        AppUser user = find(userId);
        if (user.getId().equals(actingAdmin.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You can't change your own role");
        }
        checkVersion(version, user.getVersion());
        user.setRole(role);
    }

    /**
     * Disables the account: they can't log in any more and their tags become
     * "not activated" again, with the pet and contact details and photos cleared so whoever
     * activates a tag next sees nothing of this user. The user row is kept, never deleted.
     */
    public void disable(Long userId, Long version, AppUser actingAdmin) {
        AppUser user = find(userId);
        if (user.getId().equals(actingAdmin.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You can't remove yourself");
        }
        checkVersion(version, user.getVersion());
        for (Pet pet : pets.findByOwnerOrderByPetNameAsc(user)) {
            photos.deleteById(pet.getCode());
            pet.eraseOwnerData();
        }
        user.disable();
    }

    /** The version sent back by the admin page must match the database. */
    private static void checkVersion(Long fromForm, Long current) {
        if (!Objects.equals(fromForm, current)) {
            throw new OptimisticLockingFailureException("Stale version " + fromForm + ", current is " + current);
        }
    }

    private AppUser find(Long id) {
        return users.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }
}
