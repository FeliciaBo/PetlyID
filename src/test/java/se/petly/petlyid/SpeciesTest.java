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
import se.petly.petlyid.pet.PetRepository;
import se.petly.petlyid.pet.Species;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Species is a fixed choice: the dropdown saves it, the tag page shows its character. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SpeciesTest {

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PetRepository pets;
    @Autowired EntityManager em;

    @BeforeEach
    void setUp() {
        AppUser anna = users.save(new AppUser("anna@test.se", "{noop}secret-password", Role.OWNER));
        Pet bella = new Pet("BELLA234");
        bella.setPetName("Bella");
        bella.setOwner(anna);
        pets.save(bella);
        em.flush();
    }

    @Test
    void editPageOffersTheFiveChoices() throws Exception {
        mvc.perform(get("/pets/BELLA234/edit").with(user("anna@test.se").roles("OWNER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"DOG\"")))
                .andExpect(content().string(containsString("value=\"CAT\"")))
                .andExpect(content().string(containsString("value=\"RABBIT\"")))
                .andExpect(content().string(containsString("value=\"HORSE\"")))
                .andExpect(content().string(containsString("value=\"OTHER\"")));
    }

    @Test
    @WithMockUser(username = "anna@test.se", roles = "OWNER")
    void chosenSpeciesIsSavedAndShownWithItsCharacter() throws Exception {
        mvc.perform(post("/pets/BELLA234/edit").param("contactPhone", "070-123 45 67").with(csrf())
                        .param("petName", "Bella").param("species", "RABBIT").param("version", "0"))
                .andExpect(status().is3xxRedirection());
        em.flush();
        em.clear();

        assertThat(pets.findById("BELLA234").orElseThrow().getSpecies()).isEqualTo(Species.RABBIT);
        mvc.perform(get("/t/BELLA234"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Kanin")))
                .andExpect(content().string(containsString("/images/pets/rabbit.svg")));
    }

    @Test
    @WithMockUser(username = "anna@test.se", roles = "OWNER")
    void otherAndNoSpeciesShowAPawPrint() throws Exception {
        mvc.perform(get("/t/BELLA234"))
                .andExpect(content().string(containsString("/images/pets/paw.svg")));

        mvc.perform(post("/pets/BELLA234/edit").param("contactPhone", "070-123 45 67").with(csrf())
                        .param("petName", "Bella").param("species", "OTHER").param("version", "0"))
                .andExpect(status().is3xxRedirection());
        em.flush();
        em.clear();

        mvc.perform(get("/t/BELLA234"))
                .andExpect(content().string(containsString("/images/pets/paw.svg")));
    }

    @Test
    @WithMockUser(username = "anna@test.se", roles = "OWNER")
    void unknownSpeciesIsRefusedAndNothingIsSaved() throws Exception {
        mvc.perform(post("/pets/BELLA234/edit").param("contactPhone", "070-123 45 67").with(csrf())
                        .param("petName", "Changed").param("species", "LION").param("version", "0"))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("form", "species"));
        em.flush();
        em.clear();

        Pet bella = pets.findById("BELLA234").orElseThrow();
        assertThat(bella.getPetName()).isEqualTo("Bella");
        assertThat(bella.getSpecies()).isNull();
    }
}
