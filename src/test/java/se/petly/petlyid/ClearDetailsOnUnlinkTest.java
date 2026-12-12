package se.petly.petlyid;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetPhoto;
import se.petly.petlyid.pet.PetPhotoRepository;
import se.petly.petlyid.pet.PetRepository;
import se.petly.petlyid.pet.PetStatus;
import se.petly.petlyid.pet.PictureBackground;
import se.petly.petlyid.pet.Species;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * When an admin removes a user or unlinks a tag, the old owner's pet details, contact details
 * and photo are erased, so whoever activates the tag next never sees them.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ClearDetailsOnUnlinkTest {

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PetRepository pets;
    @Autowired PetPhotoRepository photos;
    @Autowired EntityManager em;

    UUID annaId;

    @BeforeEach
    void setUp() {
        AppUser anna = users.save(new AppUser("anna@test.se", "{noop}secret-password", Role.OWNER));
        users.save(new AppUser("bertil@test.se", "{noop}secret-password", Role.OWNER));
        users.save(new AppUser("admin@test.se", "{noop}secret-password", Role.ADMIN));
        annaId = anna.getPublicId();
        for (String code : new String[] {"BELLA234", "REXX2345"}) {
            Pet pet = new Pet(code);
            pet.setOwner(anna);
            pet.setPetName(code.startsWith("B") ? "Bella" : "Rex");
            pet.setSpecies(Species.DOG);
            pet.setBreed("Labrador");
            pet.setDescription("Lives on Storgatan 1");
            pet.setBackground(PictureBackground.PLUM);
            pet.setContactName("Anna");
            pet.setContactPhone("070-123 45 67");
            pet.setContactEmail("anna@test.se");
            pet.setShowContactEmail(true);
            pets.save(pet);
            PetPhoto photo = new PetPhoto(code);
            photo.replace(new byte[] {1, 2, 3});
            photos.save(photo);
        }
        commit();
    }

    private void commit() {
        em.flush();
        em.clear();
    }

    private void assertErased(String code) {
        Pet pet = pets.findById(code).orElseThrow();
        assertThat(pet.getStatus()).isEqualTo(PetStatus.ACTIVE);
        assertThat(pet.getOwner()).isNull();
        assertThat(pet.getPetName()).isNull();
        assertThat(pet.getSpecies()).isNull();
        assertThat(pet.getBreed()).isNull();
        assertThat(pet.getDescription()).isNull();
        assertThat(pet.getBackground()).isEqualTo(PictureBackground.PINK);
        assertThat(pet.getContactName()).isNull();
        assertThat(pet.getContactPhone()).isNull();
        assertThat(pet.getContactEmail()).isNull();
        assertThat(pet.isShowContactEmail()).isFalse();
        assertThat(photos.existsById(code)).isFalse();
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void removingUserErasesTheirTagsDetailsAndPhotos() throws Exception {
        mvc.perform(post("/admin/users/" + annaId + "/disable").with(csrf()).param("version", "0"))
                .andExpect(redirectedUrl("/admin/users"));
        commit();

        assertThat(users.findByPublicId(annaId).orElseThrow().isEnabled()).isFalse(); // row still kept
        assertErased("BELLA234");
        assertErased("REXX2345");
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void unlinkingErasesTheTagsDetailsAndPhotoOnly() throws Exception {
        mvc.perform(post("/admin/tags/BELLA234/release").with(csrf()).param("version", "0"))
                .andExpect(redirectedUrl("/admin"));
        commit();

        assertErased("BELLA234");
        Pet rex = pets.findById("REXX2345").orElseThrow();
        assertThat(rex.getPetName()).isEqualTo("Rex");
        assertThat(rex.getContactPhone()).isEqualTo("070-123 45 67");
        assertThat(photos.existsById("REXX2345")).isTrue();
    }

    @Test
    void nextOwnerSeesNothingOfTheOldOne() throws Exception {
        mvc.perform(post("/admin/users/" + annaId + "/disable").with(csrf())
                        .with(user("admin@test.se").roles("ADMIN")).param("version", "0"))
                .andExpect(redirectedUrl("/admin/users"));
        commit();

        mvc.perform(post("/my/claim/BELLA234").with(csrf()).with(user("bertil@test.se").roles("OWNER"))
                .param("petName", "Pixel"));
        commit();

        mvc.perform(get("/pets/BELLA234/edit").with(user("bertil@test.se").roles("OWNER")))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        not(containsString("Bella")),
                        not(containsString("070-123")),
                        not(containsString("anna@test.se")),
                        not(containsString("Storgatan")))));
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void confirmPagesSayTheDetailsAreErased() throws Exception {
        mvc.perform(get("/admin/users/" + annaId + "/disable").param("version", "0"))
                .andExpect(content().string(allOf(
                        containsString("foton och kontaktuppgifter raderas"),
                        not(containsString("uppgifter sparas")))));
        mvc.perform(get("/admin/tags/BELLA234/release").param("version", "0"))
                .andExpect(content().string(allOf(
                        containsString("foto och kontaktuppgifter raderas"),
                        containsString("Det går inte att ångra"),
                        not(containsString("uppgifter sparas")))));
    }
}
