package se.petly.petlyid;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetRepository;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Owners choose which contact details are public. A hidden detail must never reach the
 * live tag page or the static archive (which is fully public on GitHub Pages).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ContactVisibilityTest {

    private static final String NAME = "Anna Andersson";
    private static final String PHONE = "0701234567";
    private static final String EMAIL = "bella-contact@test.se";

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PetRepository pets;
    @Autowired EntityManager em;
    @Autowired JdbcTemplate jdbc;

    AppUser anna;

    @BeforeEach
    void setUp() {
        anna = users.save(new AppUser("anna-account@test.se", "{noop}secret-password", Role.OWNER));
        users.save(new AppUser("admin@test.se", "{noop}secret-password", Role.ADMIN));
        Pet bella = new Pet("BELLA234");
        bella.setPetName("Bella");
        bella.setContactName(NAME);
        bella.setContactPhone(PHONE);
        bella.setContactEmail(EMAIL);
        bella.setOwner(anna);
        pets.save(bella);
        commit();
    }

    private void commit() {
        em.flush();
        em.clear();
    }

    private void hide(boolean name, boolean phone, boolean email) {
        Pet bella = pets.findById("BELLA234").orElseThrow();
        bella.setShowContactName(!name);
        bella.setShowContactPhone(!phone);
        bella.setShowContactEmail(!email);
        commit();
    }

    // ---------- defaults ----------

    @Test
    void nameAndPhoneAreShownAndEmailHiddenByDefault() throws Exception {
        mvc.perform(get("/t/BELLA234"))
                .andExpect(content().string(containsString(NAME)))
                .andExpect(content().string(containsString("tel:" + PHONE)))
                .andExpect(content().string(not(containsString(EMAIL))));
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void emailIsNotInTheArchiveByDefault() throws Exception {
        assertThat(archivePage("t/BELLA234/index.html")).contains(PHONE).doesNotContain(EMAIL);
    }

    @Test
    void existingRowsShowNameAndPhoneButNotEmail() {
        // a row written without the new columns, like every tag created before V7
        jdbc.update("insert into pet (code, version, status, contact_phone, created_at, updated_at) "
                + "values ('OLDROW23', 0, 'ACTIVE', '0708888888', current_timestamp, current_timestamp)");
        Map<String, Object> row = jdbc.queryForMap(
                "select show_contact_name, show_contact_phone, show_contact_email from pet where code = 'OLDROW23'");
        assertThat(row.get("show_contact_name")).isEqualTo(true);
        assertThat(row.get("show_contact_phone")).isEqualTo(true);
        assertThat(row.get("show_contact_email")).isEqualTo(false);
    }

    // ---------- live tag page ----------

    @Test
    void hiddenDetailsAreNotOnTheLivePage() throws Exception {
        hide(true, true, true);
        mvc.perform(get("/t/BELLA234"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString(NAME))))
                .andExpect(content().string(not(containsString(PHONE))))
                .andExpect(content().string(not(containsString(EMAIL))))
                .andExpect(content().string(containsString("något telefonnummer eller någon e-post här")));
    }

    @Test
    void eachDetailIsHiddenOnItsOwn() throws Exception {
        hide(false, true, false);
        mvc.perform(get("/t/BELLA234"))
                .andExpect(content().string(containsString(NAME)))
                .andExpect(content().string(not(containsString(PHONE))))
                .andExpect(content().string(containsString("mailto:" + EMAIL)))
                .andExpect(content().string(not(containsString("har inte delat"))));
    }

    @Test
    @WithMockUser(username = "anna-account@test.se", roles = "OWNER")
    void ownerStillSeesHiddenDetailsOnTheEditPage() throws Exception {
        hide(true, true, true);
        mvc.perform(get("/pets/BELLA234/edit"))
                .andExpect(content().string(containsString(PHONE)))
                .andExpect(content().string(containsString(EMAIL)))
                .andExpect(content().string(containsString("kan inte nå dig")));
    }

    // ---------- static archive ----------

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void hiddenDetailsAreNotInTheArchive() throws Exception {
        hide(true, true, true);
        String page = archivePage("t/BELLA234/index.html");
        assertThat(page).contains("Bella").doesNotContain(NAME, PHONE, EMAIL);
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void shownDetailsAreInTheArchive() throws Exception {
        hide(false, false, true);
        String page = archivePage("t/BELLA234/index.html");
        assertThat(page).contains(NAME, PHONE).doesNotContain(EMAIL);
    }

    // ---------- the edit form ----------

    @Test
    @WithMockUser(username = "anna-account@test.se", roles = "OWNER")
    void editPageTicksNameAndPhoneButNotEmailByDefault() throws Exception {
        String page = mvc.perform(get("/pets/BELLA234/edit"))
                .andExpect(content().string(not(containsString("kan inte nå dig"))))
                .andReturn().getResponse().getContentAsString();
        assertThat(checkbox(page, "showContactName")).contains("checked");
        assertThat(checkbox(page, "showContactPhone")).contains("checked");
        assertThat(checkbox(page, "showContactEmail")).doesNotContain("checked");
    }

    @Test
    @WithMockUser(username = "anna-account@test.se", roles = "OWNER")
    void untickingABoxHidesThatDetail() throws Exception {
        // a browser sends nothing for an unticked box, only Spring's "_field" marker
        mvc.perform(post("/pets/BELLA234/edit").with(csrf())
                        .param("version", "0").param("petName", "Bella")
                        .param("contactName", NAME).param("contactPhone", PHONE).param("contactEmail", EMAIL)
                        .param("showContactName", "true").param("_showContactName", "on")
                        .param("_showContactPhone", "on")
                        .param("showContactEmail", "true").param("_showContactEmail", "on"))
                .andExpect(status().is3xxRedirection());
        commit();

        Pet bella = pets.findById("BELLA234").orElseThrow();
        assertThat(bella.isShowContactName()).isTrue();
        assertThat(bella.isShowContactPhone()).isFalse();
        assertThat(bella.isShowContactEmail()).isTrue();
        assertThat(bella.getContactPhone()).isEqualTo(PHONE); // kept, just not public
        mvc.perform(get("/t/BELLA234")).andExpect(content().string(not(containsString(PHONE))));
    }

    // ---------- helpers ----------

    /** The <input> tag of one checkbox on the page. */
    private static String checkbox(String page, String field) {
        int at = page.indexOf("name=\"" + field + "\"");
        assertThat(at).as(field).isPositive();
        return page.substring(page.lastIndexOf("<input", at), page.indexOf(">", at));
    }

    private String archivePage(String path) throws Exception {
        byte[] bytes = mvc.perform(get("/admin/archive.zip"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.getName().equals(path)) {
                    return new String(zip.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
        }
        throw new AssertionError(path + " not in archive");
    }
}
