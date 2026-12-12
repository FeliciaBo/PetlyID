package se.petly.petlyid.privacy;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetPhotoRepository;
import se.petly.petlyid.pet.PetRepository;
import se.petly.petlyid.security.LoginAttemptRepository;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

/**
 * Deletes personal data when it is no longer needed (GDPR "storage limitation").
 * Runs on a timer (scheduling is switched on in PetlyIdApplication). The privacy page
 * promises these limits, so keep the two in step.
 *
 *   - Login attempts: deleted once they are older than the 15-minute rate-limit window.
 *     (Logging in also clears them; this catches attempts nobody follows up.)
 *   - Users an admin removed: the row (email, password hash) is deleted
 *     app.retention.removed-user-days after the removal. Their tags were already cleared
 *     when they were removed. Until then the email can't be used to register again.
 *
 * Accounts that are still in use are never deleted automatically: a tag must keep working
 * the day a pet gets lost, even if the owner hasn't logged in for years.
 */
@Component
public class RetentionJobs {

    static final Duration LOGIN_ATTEMPT_MAX_AGE = Duration.ofMinutes(15);

    private final LoginAttemptRepository loginAttempts;
    private final AppUserRepository users;
    private final PetRepository pets;
    private final PetPhotoRepository photos;
    private final Duration removedUserMaxAge;

    public RetentionJobs(LoginAttemptRepository loginAttempts, AppUserRepository users,
                         PetRepository pets, PetPhotoRepository photos,
                         @Value("${app.retention.removed-user-days:30}") long removedUserDays) {
        this.loginAttempts = loginAttempts;
        this.users = users;
        this.pets = pets;
        this.photos = photos;
        this.removedUserMaxAge = Duration.ofDays(removedUserDays);
    }

    /** Every hour, at quarter past. */
    @Scheduled(cron = "0 15 * * * *", zone = "Europe/Stockholm")
    public void deleteOldLoginAttempts() {
        loginAttempts.deleteOlderThan(Instant.now().minus(LOGIN_ATTEMPT_MAX_AGE));
    }

    /** Every night at 03:30 Swedish time. */
    @Scheduled(cron = "0 30 3 * * *", zone = "Europe/Stockholm")
    @Transactional
    public int deleteRemovedUsers() {
        List<AppUser> old = users.findByEnabledFalseAndDisabledAtBefore(Instant.now().minus(removedUserMaxAge));
        for (AppUser user : old) {
            // Removing a user already cleared their tags; this is only a safety net.
            for (Pet pet : pets.findByOwnerOrderByPetNameAsc(user)) {
                if (photos.existsById(pet.getCode())) {
                    photos.deleteById(pet.getCode());
                }
                pet.eraseOwnerData();
            }
            pets.flush();
            loginAttempts.deleteByEmail(user.getEmail().toLowerCase(Locale.ROOT));
            users.delete(user);
        }
        return old.size();
    }
}
