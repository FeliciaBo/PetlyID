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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Owners and finders never see a tag's code as text. It is still in links (the printed
 * QR code points at /t/CODE), but not on the page itself. Admin pages still show it.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class TagCodeHiddenTest {

    private static final String MINE = "MINE2345";
    private static final String FREE = "FREE2345";

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PetRepository pets;
    @Autowired EntityManager em;

    @BeforeEach
    void setUp() {
        AppUser anna = users.save(new AppUser("anna@test.se", "{noop}secret-password", Role.OWNER));
        Pet bella = new Pet(MINE);
        bella.setPetName("Bella");
        bella.setSpecies(Species.DOG);
        bella.setOwner(anna);
        pets.save(bella);
        pets.save(new Pet(FREE));
        em.flush();
        em.clear();
    }

    /** The page with every link, image and form address taken out: what a person reads. */
    private String visibleText(String url) throws Exception {
        String html = mvc.perform(get(url)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return html.replaceAll("(href|src|action)=\"[^\"]*\"", "");
    }

    @Test
    @WithMockUser(username = "anna@test.se", roles = "OWNER")
    void ownerPagesDoNotShowTheCode() throws Exception {
        assertThat(visibleText("/my/pets")).doesNotContain(MINE);
        assertThat(visibleText("/pets/" + MINE + "/edit")).doesNotContain(MINE);
        assertThat(visibleText("/t/" + MINE)).doesNotContain(MINE);
        assertThat(visibleText("/my/claim/" + FREE)).doesNotContain(FREE);
        assertThat(visibleText("/my/delete")).doesNotContain(MINE);
    }

    /** My pets shows the kind of animal under the name, where the code used to be. */
    @Test
    @WithMockUser(username = "anna@test.se", roles = "OWNER")
    void myPetsShowsTheSpeciesInsteadOfTheCode() throws Exception {
        assertThat(visibleText("/my/pets")).contains("Bella", "Hund").doesNotContain(MINE);
    }

    @Test
    void findersDoNotSeeTheCode() throws Exception {
        assertThat(visibleText("/t/" + MINE)).doesNotContain(MINE);
        assertThat(visibleText("/t/" + FREE)).doesNotContain(FREE);
    }
}
