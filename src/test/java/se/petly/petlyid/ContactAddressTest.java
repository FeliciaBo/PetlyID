package se.petly.petlyid;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetRepository;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;

import static org.assertj.core.api.Assertions.assertThat;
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
 * Owners can add their home address to the tag. Only a phone number or an email is required;
 * the address is optional and hidden on the tag page unless the owner ticks "show".
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ContactAddressTest {

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PetRepository pets;

    @BeforeEach
    void setUp() {
        AppUser anna = users.save(new AppUser("anna@test.se", "{noop}secret-password", Role.OWNER));
        Pet pet = new Pet("BELLA234");
        pet.setOwner(anna);
        pet.setPetName("Bella");
        pets.save(pet);
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder save() {
        return post("/pets/BELLA234/edit").with(csrf()).with(user("anna@test.se").roles("OWNER"))
                .param("version", "0").param("petName", "Bella");
    }

    @Test
    void phoneOrEmailIsRequired() throws Exception {
        mvc.perform(save().param("contactAddress", "Storgatan 1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Fyll i telefonnummer eller e-post, så att den som hittar ditt djur kan nå dig.")));
        assertThat(pets.findById("BELLA234").orElseThrow().getContactAddress()).isNull();
    }

    @Test
    void emailAloneIsEnough() throws Exception {
        mvc.perform(save().param("contactEmail", "anna@example.se"))
                .andExpect(redirectedUrl("/pets/BELLA234/edit"));
    }

    @Test
    void addressIsSavedButHiddenUnlessTicked() throws Exception {
        mvc.perform(save().param("contactPhone", "070-123 45 67").param("contactAddress", "Storgatan 1\n123 45 Staden"))
                .andExpect(redirectedUrl("/pets/BELLA234/edit"));
        assertThat(pets.findById("BELLA234").orElseThrow().getContactAddress()).isEqualTo("Storgatan 1\n123 45 Staden");
        mvc.perform(get("/t/BELLA234")).andExpect(content().string(not(containsString("Storgatan 1"))));
    }

    @Test
    void tickedAddressIsShownOnTheTagPage() throws Exception {
        mvc.perform(save().param("contactPhone", "070-123 45 67")
                        .param("contactAddress", "Storgatan 1").param("showContactAddress", "true"))
                .andExpect(redirectedUrl("/pets/BELLA234/edit"));
        mvc.perform(get("/t/BELLA234")).andExpect(content().string(containsString("Storgatan 1")));
    }

    @Test
    void addressIsTooLongOver300Characters() throws Exception {
        mvc.perform(save().param("contactPhone", "070").param("contactAddress", "x".repeat(301)))
                .andExpect(status().isOk());
        assertThat(pets.findById("BELLA234").orElseThrow().getContactAddress()).isNull();
    }

    @Test
    void erasingOwnerDataClearsTheAddress() {
        Pet pet = pets.findById("BELLA234").orElseThrow();
        pet.setContactAddress("Storgatan 1");
        pet.setShowContactAddress(true);
        pet.eraseOwnerData();
        assertThat(pet.getContactAddress()).isNull();
        assertThat(pet.isShowContactAddress()).isFalse();
    }
}
