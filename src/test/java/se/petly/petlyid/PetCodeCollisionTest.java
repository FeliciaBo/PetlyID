package se.petly.petlyid;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * A new tag with a code that already exists must fail on the primary key,
 * never overwrite the existing tag.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class PetCodeCollisionTest {

    @Autowired PetRepository pets;
    @Autowired EntityManager em;

    @Test
    void newTagWithExistingCodeIsRejected() {
        Pet existing = new Pet("DUPE2345");
        existing.setPetName("Bella");
        pets.saveAndFlush(existing);
        em.clear(); // forget it in memory, like a separate request would

        assertThatThrownBy(() -> pets.saveAndFlush(new Pet("DUPE2345")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void existingTagCanStillBeUpdated() {
        pets.saveAndFlush(new Pet("KEEP2345"));
        em.clear();

        Pet loaded = pets.findById("KEEP2345").orElseThrow();
        assertThat(loaded.isNew()).isFalse();
        loaded.setPetName("Rex");
        pets.saveAndFlush(loaded);
        em.clear();

        assertThat(pets.findById("KEEP2345").orElseThrow().getPetName()).isEqualTo("Rex");
    }
}
