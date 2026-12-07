package se.petly.petlyid.user;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetRepository;

/**
 * Admin actions on users. An admin can never change or remove their own account,
 * which guarantees there is always at least one admin left.
 */
@Service
@Transactional
public class UserAdminService {

    private final AppUserRepository users;
    private final PetRepository pets;

    public UserAdminService(AppUserRepository users, PetRepository pets) {
        this.users = users;
        this.pets = pets;
    }

    public void changeRole(Long userId, Role role, AppUser actingAdmin) {
        AppUser user = find(userId);
        if (user.getId().equals(actingAdmin.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You can't change your own role");
        }
        user.setRole(role);
    }

    /** Removes the account. Their tags become "not activated" again. */
    public void delete(Long userId, AppUser actingAdmin) {
        AppUser user = find(userId);
        if (user.getId().equals(actingAdmin.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You can't remove yourself");
        }
        for (Pet pet : pets.findByOwnerOrderByPetNameAsc(user)) {
            pet.setOwner(null);
        }
        users.delete(user);
    }

    private AppUser find(Long id) {
        return users.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }
}
