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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetRepository;
import se.petly.petlyid.pet.Species;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The static archive (GitHub Pages fallback + backup): admin only, one page per tag,
 * only public info, and nothing that needs the app (no login, forms, edit links or scripts).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class StaticArchiveTest {

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PetRepository pets;
    @Autowired EntityManager em;

    @BeforeEach
    void setUp() {
        AppUser anna = users.save(new AppUser("anna-account@test.se", "{noop}secret-password", Role.OWNER));
        users.save(new AppUser("admin@test.se", "{noop}secret-password", Role.ADMIN));

        Pet bella = new Pet("BELLA234");
        bella.setPetName("Bella");
        bella.setSpecies(Species.DOG);
        bella.setContactName("Anna");
        bella.setContactPhone("0701234567");
        bella.setContactEmail("bella-contact@test.se");
        bella.setShowContactEmail(true); // hidden by default; this test needs it shown
        bella.setOwner(anna);
        pets.save(bella);

        pets.save(new Pet("FREE2345")); // not activated

        Pet old = new Pet("OLD23456");
        old.setPetName("Old");
        old.setContactPhone("0709999999");
        old.retire();
        pets.save(old);

        em.flush();
        em.clear();
    }

    // ---------- who may export ----------

    @Test
    void visitorIsSentToLogin() throws Exception {
        mvc.perform(get("/admin/archive.zip"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    @WithMockUser(username = "anna-account@test.se", roles = "OWNER")
    void ownerIsForbidden() throws Exception {
        mvc.perform(get("/admin/archive.zip"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void adminPageHasExportButton() throws Exception {
        mvc.perform(get("/admin"))
                .andExpect(content().string(containsString("/admin/archive.zip")));
    }

    // ---------- what the zip contains ----------

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void zipHasOnePagePerTagPlusAssets() throws Exception {
        Map<String, String> zip = exportZip();

        assertThat(zip).containsKeys(
                "t/BELLA234/index.html", "t/FREE2345/index.html", "t/OLD23456/index.html",
                "index.html", "404.html", ".nojekyll", "css/style.css");
        assertThat(zip.get("css/style.css")).contains(".card");
        // the archive has no scripts: the tag scanner (js/) stays in the live app
        assertThat(zip.keySet()).noneMatch(path -> path.startsWith("js/"));
        // the design's font and pictures travel with it, so archive pages look the same
        assertThat(zip).containsKeys("css/fonts/poppins-400.woff2", "images/pets/dog.svg",
                "images/pets/mascot.svg", "images/favicon.svg");
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void archivePagesShowTheContactAddress() throws Exception {
        Map<String, String> files = exportZip();
        for (String path : List.of("index.html", "404.html", "t/BELLA234/index.html", "t/FREE2345/index.html")) {
            assertThat(files.get(path)).as(path).contains("href=\"mailto:petly.id.uf@outlook.com\"");
        }
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void activatedTagShowsPublicInfoOnly() throws Exception {
        String page = exportZip().get("t/BELLA234/index.html");

        assertThat(page).contains("Bella", "Anna", "0701234567", "bella-contact@test.se");
        assertThat(page).doesNotContain("BELLA234"); // the tag code is never shown
        assertThat(page).doesNotContain("anna-account@test.se"); // the owner's account email is never public
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void unactivatedTagSaysNotInUse() throws Exception {
        String page = exportZip().get("t/FREE2345/index.html");

        assertThat(page).contains("Den här brickan används inte").doesNotContain("FREE2345");
        assertThat(page).doesNotContain("Aktivera", "/my/claim");
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void retiredTagSaysNoLongerInUse() throws Exception {
        String page = exportZip().get("t/OLD23456/index.html");

        assertThat(page).contains("används inte längre");
        assertThat(page).doesNotContain("0709999999");
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void pagesWorkWithoutTheApp() throws Exception {
        Map<String, String> zip = exportZip();

        for (String path : new String[]{"t/BELLA234/index.html", "t/FREE2345/index.html",
                "t/OLD23456/index.html", "index.html", "404.html"}) {
            String page = zip.get(path);
            assertThat(page).as(path).doesNotContain("<script", "<form", "Logga in", "Logga ut", "lang=en",
                    "/login", "/edit", "/admin", "/my/");
        }
        // relative links, so the pages work wherever the files are served from
        assertThat(zip.get("t/BELLA234/index.html")).contains("href=\"../../css/style.css\"");
        assertThat(zip.get("t/BELLA234/index.html")).contains("src=\"../../images/pets/dog.svg\"");
        assertThat(zip.get("index.html")).contains("href=\"css/style.css\"");
    }

    // ---------- the live site is unchanged ----------

    @Test
    @WithMockUser(username = "anna-account@test.se", roles = "OWNER")
    void liveTagPageStillHasEditLinkAndMenu() throws Exception {
        mvc.perform(get("/t/BELLA234"))
                .andExpect(content().string(containsString("/pets/BELLA234/edit")))
                .andExpect(content().string(containsString("href=\"/my/profile\"")))
                .andExpect(content().string(containsString("href=\"/css/style.css\"")));
    }

    @Test
    void liveUnactivatedTagStillOffersActivation() throws Exception {
        mvc.perform(get("/t/FREE2345"))
                .andExpect(content().string(containsString("Aktivera brickan")))
                .andExpect(content().string(containsString("/t/FREE2345/setup")));
    }

    // ---------- helpers ----------

    /** Downloads the archive and returns every file in it as text, by path. */
    private Map<String, String> exportZip() throws Exception {
        MvcResult result = mvc.perform(get("/admin/archive.zip"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/zip"))
                .andExpect(header().string("Content-Disposition", containsString("petly-archive-")))
                .andReturn();
        return unzip(result.getResponse().getContentAsByteArray());
    }

    private static Map<String, String> unzip(byte[] bytes) throws IOException {
        Map<String, String> files = new HashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                files.put(entry.getName(), new String(zip.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return files;
    }
}
