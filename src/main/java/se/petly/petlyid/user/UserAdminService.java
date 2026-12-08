package se.petly.petlyid.user;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetPhotoRepository;
import se.petly.petlyid.pet.PetRepository;
import se.petly.petlyid.security.LoginAttemptService;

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
    private final PasswordEncoder encoder;
    private final LoginAttemptService loginAttempts;

    public UserAdminService(AppUserRepository users, PetRepository pets, PetPhotoRepository photos,
                            PasswordEncoder encoder, LoginAttemptService loginAttempts) {
        this.users = users;
        this.pets = pets;
        this.photos = photos;
        this.encoder = encoder;
        this.loginAttempts = loginAttempts;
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

    /**
     * Gives the user a new random temporary password and returns it in plain text, so the
     * admin can pass it on. Only the hash is stored. The user must change it at their next
     * login. An admin can't reset their own password this way (they use Profile).
     */
    public String resetPassword(Long userId, Long version, AppUser actingAdmin) {
        AppUser user = find(userId);
        if (user.getId().equals(actingAdmin.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "You can't reset your own password here, use Profile");
        }
        if (!user.isEnabled()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That user has been removed");
        }
        checkVersion(version, user.getVersion());
        String temporary = TemporaryPasswords.generate();
        user.resetToTemporaryPassword(encoder.encode(temporary));
        // A locked-out owner (too many wrong attempts) can log in with it straight away
        loginAttempts.clear(user.getEmail());
        return temporary;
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
