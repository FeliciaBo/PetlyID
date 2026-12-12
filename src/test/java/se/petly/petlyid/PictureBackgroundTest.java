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
import se.petly.petlyid.pet.PictureBackground;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Owners pick one of a few set backgrounds for the square behind their pet's picture. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PictureBackgroundTest {

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PetRepository pets;
    @Autowired EntityManager em;

    @BeforeEach
    void setUp() {
        AppUser owner = users.save(new AppUser("owner@test.se", "{noop}secret-password", Role.OWNER));
        Pet bella = new Pet("BELLA234");
        bella.setPetName("Bella");
        bella.setOwner(owner);
        pets.save(bella);
        em.flush();
    }

    @Test
    void defaultIsSoftPink() throws Exception {
        mvc.perform(get("/t/BELLA234"))
                .andExpect(content().string(containsString("class=\"pet-picture bg-pink\"")));
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void editPageOffersEveryBackground() throws Exception {
        var page = mvc.perform(get("/pets/BELLA234/edit")).andExpect(status().isOk());
        for (PictureBackground b : PictureBackground.values()) {
            page.andExpect(content().string(containsString("value=\"" + b.name() + "\"")));
        }
        // the names, in Swedish (messages.properties)
        for (String name : new String[] {"Ljusrosa", "Rosa", "Plommon", "Ljusgrå"}) {
            page.andExpect(content().string(containsString(name)));
        }
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void chosenBackgroundIsSavedAndShown() throws Exception {
        mvc.perform(post("/pets/BELLA234/edit").param("contactPhone", "070-123 45 67").with(csrf())
                        .param("petName", "Bella").param("background", "PLUM").param("version", "0"))
                .andExpect(status().is3xxRedirection());
        em.flush();
        em.clear();

        assertThat(pets.findById("BELLA234").orElseThrow().getBackground()).isEqualTo(PictureBackground.PLUM);
        mvc.perform(get("/t/BELLA234"))
                .andExpect(content().string(containsString("class=\"pet-picture bg-plum\"")));
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void unknownBackgroundIsRefused() throws Exception {
        mvc.perform(post("/pets/BELLA234/edit").param("contactPhone", "070-123 45 67").with(csrf())
                        .param("petName", "Bella").param("background", "<script>").param("version", "0"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Välj en av bakgrunderna")));
        em.flush();
        em.clear();
        assertThat(pets.findById("BELLA234").orElseThrow().getBackground()).isEqualTo(PictureBackground.PINK);
    }

    @Test
    void databaseOnlyAcceptsKnownBackgrounds() {
        assertThat(em.createNativeQuery("select count(*) from pet where background is null").getSingleResult())
                .isNotNull();
        org.junit.jupiter.api.Assertions.assertThrows(Exception.class, () -> {
            em.createNativeQuery("update pet set background = 'GOLD' where code = 'BELLA234'").executeUpdate();
            em.flush();
        });
    }
}
