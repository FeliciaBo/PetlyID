package se.petly.petlyid;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetRepository;
import se.petly.petlyid.pet.PetService;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Claiming a tag must be atomic: when two owners claim the same tag,
 * the second one loses and the first one keeps it.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class PetClaimTest {

    @Autowired PetService petService;
    @Autowired PetRepository pets;
    @Autowired AppUserRepository users;

    AppUser anna;
    AppUser bob;

    @BeforeEach
    void setUp() {
        anna = users.save(new AppUser("anna@test.se", "{noop}secret-password", Role.OWNER));
        bob = users.save(new AppUser("bob@test.se", "{noop}secret-password", Role.OWNER));
        pets.save(new Pet("FREE2345"));
    }

    @Test
    void conditionalUpdateLetsOnlyTheFirstClaimerWin() {
        assertThat(pets.claimIfUnowned("FREE2345", anna, Instant.now())).isEqualTo(1);
        assertThat(pets.claimIfUnowned("FREE2345", bob, Instant.now())).isEqualTo(0);

        assertThat(ownerEmail("FREE2345")).isEqualTo("anna@test.se");
    }

    @Test
    void secondOwnerGetsConflictAndFirstKeepsTheTag() {
        petService.claim("FREE2345", anna);

        assertThatThrownBy(() -> petService.claim("FREE2345", bob))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
        assertThat(ownerEmail("FREE2345")).isEqualTo("anna@test.se");
    }

    @Test
    void claimingYourOwnTagAgainIsFine() {
        petService.claim("FREE2345", anna);
        petService.claim("free2345", anna); // lower case is normalized too

        assertThat(ownerEmail("FREE2345")).isEqualTo("anna@test.se");
    }

    @Test
    void claimingUnknownTagGives404() {
        assertThatThrownBy(() -> petService.claim("NOPE9999", anna))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    private String ownerEmail(String code) {
        return pets.findById(code).orElseThrow().getOwner().getEmail();
    }
}
