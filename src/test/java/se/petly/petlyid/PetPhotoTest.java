package se.petly.petlyid;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetPhotoRepository;
import se.petly.petlyid.pet.PetRepository;
import se.petly.petlyid.pet.PetService;
import se.petly.petlyid.pet.PhotoProcessor;
import se.petly.petlyid.pet.Species;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pet photos: owners upload one per tag, it is shrunk and stripped of EXIF (location) data,
 * shown on the public tag page and in the static archive, and gone when the tag changes hands.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PetPhotoTest {

    private static final String SECRET = "SECRET-GPS-59.3293N-18.0686E";

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired PetRepository pets;
    @Autowired PetPhotoRepository photos;
    @Autowired PetService petService;
    @Autowired EntityManager em;

    @BeforeEach
    void setUp() {
        AppUser owner = users.save(new AppUser("owner@test.se", "{noop}secret-password", Role.OWNER));
        users.save(new AppUser("other@test.se", "{noop}secret-password", Role.OWNER));
        users.save(new AppUser("admin@test.se", "{noop}secret-password", Role.ADMIN));

        Pet bella = new Pet("BELLA234");
        bella.setPetName("Bella");
        bella.setSpecies(Species.DOG);
        bella.setOwner(owner);
        pets.save(bella);

        pets.save(new Pet("FREE2345")); // not activated
        em.flush();
    }

    // ---------- uploading ----------

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void uploadedPhotoIsShownOnTheTagPageInsteadOfTheCartoon() throws Exception {
        mvc.perform(get("/t/BELLA234"))
                .andExpect(content().string(containsString("images/pets/dog.svg")))
                .andExpect(content().string(not(containsString("photo.jpg"))));

        upload(landscapeJpegTurnedByExif(600, 400))
                .andExpect(redirectedUrl("/pets/BELLA234/edit#photo"))
                .andExpect(flash().attribute("photoMessage", "Fotot är sparat ✓"));

        mvc.perform(get("/t/BELLA234"))
                .andExpect(content().string(containsString("/t/BELLA234/photo.jpg?v=")))
                .andExpect(content().string(containsString("alt=\"Foto på Bella\"")))
                .andExpect(content().string(not(containsString("images/pets/dog.svg"))));
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void storedPhotoIsSmallUprightAndHasNoExifData() throws Exception {
        upload(landscapeJpegTurnedByExif(1200, 800)); // noisy, so about 600 KB as uploaded (under the 1 MB limit)

        byte[] served = mvc.perform(get("/t/BELLA234/photo.jpg"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/jpeg"))
                .andReturn().getResponse().getContentAsByteArray();

        assertThat(served.length).isLessThanOrEqualTo(PhotoProcessor.MAX_BYTES);
        String raw = new String(served, StandardCharsets.ISO_8859_1);
        assertThat(raw).doesNotContain("Exif", SECRET);
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(served));
        // the camera said "turn a quarter", so the 3:2 landscape becomes portrait
        assertThat(image.getHeight()).isGreaterThan(image.getWidth());
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void photoOverOneMegabyteIsRefusedWithAMessageThatSaysTheLimit() throws Exception {
        upload(landscapeJpegTurnedByExif(3000, 2000)) // noisy, so several MB as uploaded
                .andExpect(redirectedUrl("/pets/BELLA234/edit#photo"))
                .andExpect(flash().attribute("photoError", "Fotot är för stort. Välj ett som är mindre än 1 MB."));
        assertThat(photos.existsById("BELLA234")).isFalse();
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void editPageSaysPhotosCanBeUpToOneMegabyte() throws Exception {
        mvc.perform(get("/pets/BELLA234/edit"))
                .andExpect(content().string(containsString("JPEG, PNG eller GIF, upp till 1 MB.")))
                .andExpect(content().string(containsString("data-max-bytes=\"1048576\"")))
                .andExpect(content().string(containsString("Välj ett som är mindre än 1 MB.")));
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void editPageShrinksBigPhotosInTheBrowserBeforeUploading() throws Exception {
        mvc.perform(get("/pets/BELLA234/edit"))
                .andExpect(content().string(containsString("/js/shrink-photo.js")))
                .andExpect(content().string(containsString("Stora foton görs mindre automatiskt innan de skickas")));
        mvc.perform(get("/js/shrink-photo.js"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("window.petlyShrinkPhoto")));
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void pngWithTransparencyIsAccepted() throws Exception {
        BufferedImage png = new BufferedImage(300, 200, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(png, "png", bytes);

        upload(bytes.toByteArray(), "bella.png", "image/png")
                .andExpect(flash().attribute("photoMessage", "Fotot är sparat ✓"));
        assertThat(photos.existsById("BELLA234")).isTrue();
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void fileThatIsNotAPictureIsRefusedWithAMessage() throws Exception {
        upload("not a picture".getBytes(StandardCharsets.UTF_8), "notes.jpg", "image/jpeg")
                .andExpect(redirectedUrl("/pets/BELLA234/edit#photo"))
                .andExpect(flash().attribute("photoError", containsString("ingen bild som vi kan läsa")));
        assertThat(photos.existsById("BELLA234")).isFalse();
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void newUploadReplacesTheOldPhoto() throws Exception {
        upload(landscapeJpegTurnedByExif(600, 400));
        upload(landscapeJpegTurnedByExif(500, 300));
        em.flush();
        assertThat(photos.count()).isEqualTo(1);
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void editPageHasPhotoFormWithCsrfTokenInTheUrl() throws Exception {
        mvc.perform(get("/pets/BELLA234/edit"))
                .andExpect(content().string(containsString("enctype=\"multipart/form-data\"")))
                .andExpect(content().string(containsString("/pets/BELLA234/photo?_csrf=")))
                .andExpect(content().string(containsString("Ladda upp foto")))
                .andExpect(content().string(not(containsString("Ta bort foto"))));
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void editPageSaysThePhotoIsSavedAsSoonAsItIsChosen() throws Exception {
        mvc.perform(get("/pets/BELLA234/edit"))
                .andExpect(content().string(containsString("id=\"photo\"")))
                .andExpect(content().string(containsString("Välj foto")))
                .andExpect(content().string(containsString("Fotot sparas direkt när du har valt det.")))
                .andExpect(content().string(containsString("data-uploading=\"Sparar fotot …\"")));
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void uploadWithoutCsrfTokenIsRefusedAndGoesBackToTheEditPageWithAMessage() throws Exception {
        // no csrf(): like a page opened before the server restarted or the login ran out
        mvc.perform(multipart("/pets/BELLA234/photo")
                        .file(new MockMultipartFile("photo", "bella.jpg", "image/jpeg", landscapeJpegTurnedByExif(60, 40))))
                .andExpect(redirectedUrl("/pets/BELLA234/edit?photoExpired#photo"));
        assertThat(photos.existsById("BELLA234")).isFalse();

        mvc.perform(get("/pets/BELLA234/edit").param("photoExpired", ""))
                .andExpect(content().string(containsString("så fotot sparades inte. Välj det igen.")));
    }

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void otherFormsWithoutATokenAreStillRefused() throws Exception {
        mvc.perform(post("/pets/BELLA234/photo/remove")).andExpect(status().isForbidden());
    }

    // ---------- removing ----------

    @Test
    @WithMockUser(username = "owner@test.se", roles = "OWNER")
    void removedPhotoIsGoneAndTheCartoonIsBack() throws Exception {
        upload(landscapeJpegTurnedByExif(600, 400));
        mvc.perform(get("/pets/BELLA234/edit"))
                .andExpect(content().string(containsString("Ta bort foto")));

        mvc.perform(post("/pets/BELLA234/photo/remove").with(csrf()))
                .andExpect(redirectedUrl("/pets/BELLA234/edit#photo"));

        mvc.perform(get("/t/BELLA234/photo.jpg")).andExpect(status().isNotFound());
        mvc.perform(get("/t/BELLA234"))
                .andExpect(content().string(containsString("images/pets/dog.svg")));
    }

    @Test
    void unlinkingTheTagDeletesThePhoto() throws Exception {
        AppUser owner = users.findByEmailIgnoreCase("owner@test.se").orElseThrow();
        petService.setPhoto("BELLA234", owner, landscapeJpegTurnedByExif(600, 400));
        em.flush();

        petService.release("BELLA234", pets.findById("BELLA234").orElseThrow().getVersion());
        em.flush();

        assertThat(photos.existsById("BELLA234")).isFalse(); // the next owner never sees it
    }

    @Test
    void retiringTheTagDeletesThePhoto() throws Exception {
        AppUser owner = users.findByEmailIgnoreCase("owner@test.se").orElseThrow();
        petService.setPhoto("BELLA234", owner, landscapeJpegTurnedByExif(600, 400));
        em.flush();

        petService.retire("BELLA234", pets.findById("BELLA234").orElseThrow().getVersion());
        em.flush();

        assertThat(photos.existsById("BELLA234")).isFalse();
        mvc.perform(get("/t/BELLA234/photo.jpg")).andExpect(status().isNotFound());
    }

    // ---------- who may ----------

    @Test
    void visitorCannotUploadAndIsSentToLogin() throws Exception {
        upload(landscapeJpegTurnedByExif(60, 40))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
        assertThat(photos.existsById("BELLA234")).isFalse();
    }

    @Test
    @WithMockUser(username = "other@test.se", roles = "OWNER")
    void otherOwnerCannotUploadOrRemove() throws Exception {
        upload(landscapeJpegTurnedByExif(60, 40)).andExpect(status().isForbidden());
        mvc.perform(post("/pets/BELLA234/photo/remove").with(csrf())).andExpect(status().isForbidden());
        assertThat(photos.existsById("BELLA234")).isFalse();
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void adminCanUploadForAnyPet() throws Exception {
        upload(landscapeJpegTurnedByExif(60, 40)).andExpect(redirectedUrl("/pets/BELLA234/edit#photo"));
        assertThat(photos.existsById("BELLA234")).isTrue();
    }

    @Test
    void tagWithoutPhotoOrNotActivatedGives404ForThePhoto() throws Exception {
        mvc.perform(get("/t/BELLA234/photo.jpg")).andExpect(status().isNotFound());
        mvc.perform(get("/t/FREE2345/photo.jpg")).andExpect(status().isNotFound());
        mvc.perform(get("/t/NOPE9999/photo.jpg")).andExpect(status().isNotFound());
    }

    // ---------- static archive ----------

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void archiveHasThePhotoNextToItsTagPage() throws Exception {
        AppUser owner = users.findByEmailIgnoreCase("owner@test.se").orElseThrow();
        petService.setPhoto("BELLA234", owner, landscapeJpegTurnedByExif(600, 400));
        em.flush();
        em.clear();

        Map<String, byte[]> zip = exportZip();

        assertThat(zip).containsKey("t/BELLA234/photo.jpg");
        assertThat(zip.get("t/BELLA234/photo.jpg")).isEqualTo(photos.findById("BELLA234").orElseThrow().getContent());
        String page = new String(zip.get("t/BELLA234/index.html"), StandardCharsets.UTF_8);
        assertThat(page).contains("src=\"photo.jpg\"").doesNotContain("/t/BELLA234/photo.jpg");
        assertThat(zip).doesNotContainKey("t/FREE2345/photo.jpg");
    }

    @Test
    @WithMockUser(username = "admin@test.se", roles = "ADMIN")
    void archivePageWithoutPhotoShowsTheCartoon() throws Exception {
        String page = new String(exportZip().get("t/BELLA234/index.html"), StandardCharsets.UTF_8);
        assertThat(page).contains("src=\"../../images/pets/dog.svg\"").doesNotContain("photo.jpg");
    }

    // ---------- helpers ----------

    private org.springframework.test.web.servlet.ResultActions upload(byte[] bytes) throws Exception {
        return upload(bytes, "bella.jpg", "image/jpeg");
    }

    private org.springframework.test.web.servlet.ResultActions upload(byte[] bytes, String name, String type) throws Exception {
        return mvc.perform(multipart("/pets/BELLA234/photo")
                .file(new MockMultipartFile("photo", name, type, bytes))
                .with(csrf()));
    }

    /**
     * A noisy landscape JPEG (noise compresses badly, like a real photo) with an EXIF block that
     * says "turn a quarter right" (orientation 6), as phones write it, plus a fake GPS text.
     */
    static byte[] landscapeJpegTurnedByExif(int width, int height) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Random random = new Random(42);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                image.setRGB(x, y, random.nextInt(0x1000000));
            }
        }
        ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
        ImageIO.write(image, "jpeg", jpeg);
        byte[] plain = jpeg.toByteArray();

        // APP1 "Exif": little-endian TIFF header, IFD0 with one entry: Orientation (0x0112) = 6
        ByteArrayOutputStream exif = new ByteArrayOutputStream();
        exif.writeBytes("Exif\0\0".getBytes(StandardCharsets.ISO_8859_1));
        exif.writeBytes(new byte[]{'I', 'I', 0x2A, 0, 8, 0, 0, 0,        // header, IFD0 at offset 8
                1, 0,                                                     // 1 entry
                0x12, 0x01, 3, 0, 1, 0, 0, 0, 6, 0, 0, 0,                 // orientation SHORT x1 = 6
                0, 0, 0, 0});                                             // no next IFD
        exif.writeBytes(SECRET.getBytes(StandardCharsets.ISO_8859_1));
        byte[] payload = exif.toByteArray();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(plain, 0, 2);                                           // SOI
        out.write(0xFF);
        out.write(0xE1);
        out.write((payload.length + 2) >> 8);
        out.write((payload.length + 2) & 0xFF);
        out.writeBytes(payload);
        out.write(plain, 2, plain.length - 2);
        return out.toByteArray();
    }

    private Map<String, byte[]> exportZip() throws Exception {
        MvcResult result = mvc.perform(get("/admin/archive.zip")).andExpect(status().isOk()).andReturn();
        Map<String, byte[]> files = new HashMap<>();
        try (ZipInputStream zip = new ZipInputStream(
                new ByteArrayInputStream(result.getResponse().getContentAsByteArray()), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                files.put(entry.getName(), zip.readAllBytes());
            }
        }
        return files;
    }
}
