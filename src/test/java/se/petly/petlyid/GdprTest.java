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
import se.petly.petlyid.privacy.RetentionJobs;
import se.petly.petlyid.security.LoginAttempt;
import se.petly.petlyid.security.LoginAttemptRepository;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * GDPR: "Download my data" (right of access and portability) and the limits on how long
 * data is kept (RetentionJobs, retiring a tag).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class GdprTest {

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PetRepository pets;
    @Autowired PetPhotoRepository photos;
    @Autowired LoginAttemptRepository loginAttempts;
    @Autowired RetentionJobs retention;
    @Autowired EntityManager em;

    Long annaId;
    Long bertilId;

    @BeforeEach
    void setUp() {
        AppUser anna = users.save(new AppUser("anna@test.se", "{noop}anna-secret-hash", Role.OWNER));
        AppUser bertil = users.save(new AppUser("bertil@test.se", "{noop}secret-password", Role.OWNER));
        users.save(new AppUser("admin@test.se", "{noop}secret-password", Role.ADMIN));
        annaId = anna.getId();
        bertilId = bertil.getId();

        Pet bella = new Pet("BELLA234");
        bella.setOwner(anna);
        bella.setPetName("Bella");
        bella.setContactPhone("070-123 45 67");
        bella.setContactEmail("anna.private@test.se");
        pets.save(bella);
        PetPhoto photo = new PetPhoto("BELLA234");
        photo.replace(new byte[] {7, 7, 7});
        photos.save(photo);

        Pet rex = new Pet("REXX2345");
        rex.setOwner(bertil);
        rex.setPetName("Rex");
        rex.setContactPhone("070-999 99 99");
        pets.save(rex);
        commit();
    }

    private void commit() {
        em.flush();
        em.clear();
    }

    // ---------- download my data ----------

    @Test
    @WithMockUser(username = "anna@test.se", roles = "OWNER")
    void downloadGivesAZipWithOwnDataAndPhotos() throws Exception {
        byte[] zip = mvc.perform(get("/my/data"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/zip"))
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andReturn().getResponse().getContentAsByteArray();

        Map<String, byte[]> files = unzip(zip);
        assertThat(files).containsKeys("petly-id-data.json", "photos/BELLA234.jpg");
        assertThat(files.get("photos/BELLA234.jpg")).containsExactly(7, 7, 7);

        String json = new String(files.get("petly-id-data.json"), StandardCharsets.UTF_8);
        assertThat(json).contains("anna@test.se", "BELLA234", "Bella", "070-123 45 67", "anna.private@test.se");
        // never someone else's data, the password hash or the internal id
        assertThat(json).doesNotContain("REXX2345", "Rex", "bertil", "anna-secret-hash", "passwordHash");
    }

    @Test
    void downloadNeedsLogin() throws Exception {
        mvc.perform(get("/my/data"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    @WithMockUser(username = "anna@test.se", roles = "OWNER")
    void profileHasDownloadButton() throws Exception {
        mvc.perform(get("/my/profile"))
                .andExpect(content().string(containsString("Ladda ner mina uppgifter")))
                .andExpect(content().string(containsString("href=\"/my/data\"")));
    }

    // ---------- retention ----------

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void retiringATagErasesWhatWasOnIt() throws Exception {
        mvc.perform(post("/admin/tags/BELLA234/retire").with(csrf()).param("version", "0"))
                .andExpect(status().is3xxRedirection());
        commit();

        Pet bella = pets.findById("BELLA234").orElseThrow();
        assertThat(bella.getStatus()).isEqualTo(PetStatus.RETIRED);
        assertThat(bella.getOwner()).isNull();
        assertThat(bella.getPetName()).isNull();
        assertThat(bella.getContactPhone()).isNull();
        assertThat(bella.getContactEmail()).isNull();
        assertThat(photos.existsById("BELLA234")).isFalse();
    }

    @Test
    void removedUsersAreDeletedAfter30DaysNotBefore() {
        AppUser bertil = users.findById(bertilId).orElseThrow();
        bertil.disable();
        AppUser anna = users.findById(annaId).orElseThrow();
        anna.disable();
        users.save(bertil);
        users.save(anna);
        commit();
        // Bertil was removed 31 days ago, Anna 29 days ago
        setDisabledAt(bertilId, Instant.now().minus(Duration.ofDays(31)));
        setDisabledAt(annaId, Instant.now().minus(Duration.ofDays(29)));
        loginAttempts.saveAndFlush(new LoginAttempt("bertil@test.se", Instant.now()));

        int deleted = retention.deleteRemovedUsers();
        commit();

        assertThat(deleted).isEqualTo(1);
        assertThat(users.findById(bertilId)).isEmpty();
        assertThat(users.findById(annaId)).isPresent();
        assertThat(loginAttempts.countByEmailAndAttemptedAtAfter("bertil@test.se", Instant.EPOCH)).isZero();
        // the tag itself stays, so the printed code keeps working
        assertThat(pets.findById("REXX2345").orElseThrow().getOwner()).isNull();
    }

    @Test
    void enabledUsersAreNeverDeletedAutomatically() {
        retention.deleteRemovedUsers();
        commit();
        assertThat(users.findById(annaId)).isPresent();
        assertThat(users.findById(bertilId)).isPresent();
    }

    @Test
    void disablingSavesWhen() {
        AppUser bertil = users.findById(bertilId).orElseThrow();
        bertil.disable();
        assertThat(bertil.getDisabledAt()).isNotNull();
    }

    @Test
    void oldLoginAttemptsAreDeleted() {
        loginAttempts.saveAndFlush(new LoginAttempt("old@test.se", Instant.now().minus(Duration.ofMinutes(20))));
        loginAttempts.saveAndFlush(new LoginAttempt("new@test.se", Instant.now()));

        retention.deleteOldLoginAttempts();
        commit();

        assertThat(loginAttempts.countByEmailAndAttemptedAtAfter("old@test.se", Instant.EPOCH)).isZero();
        assertThat(loginAttempts.countByEmailAndAttemptedAtAfter("new@test.se", Instant.EPOCH)).isEqualTo(1);
    }

    @Test
    void privacyPageNamesTheLimits() throws Exception {
        mvc.perform(get("/privacy"))
                .andExpect(content().string(containsString("raderas efter 30 dagar")))
                .andExpect(content().string(containsString("15 minuter")))
                .andExpect(content().string(containsString("Ladda ner mina uppgifter")))
                .andExpect(content().string(containsString("Data Privacy Framework")));
    }

    private void setDisabledAt(Long userId, Instant when) {
        em.createNativeQuery("update app_user set disabled_at = :when where id = :id")
                .setParameter("when", when).setParameter("id", userId).executeUpdate();
        commit();
    }

    private static Map<String, byte[]> unzip(byte[] zip) throws IOException {
        Map<String, byte[]> files = new HashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                files.put(entry.getName(), in.readAllBytes());
            }
        }
        return files;
    }
}
