package se.petly.petlyid.privacy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetPhoto;
import se.petly.petlyid.pet.PetPhotoRepository;
import se.petly.petlyid.pet.PetRepository;
import se.petly.petlyid.user.AppUser;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * "Download my data" on the Profile page (GDPR right of access, article 15, and data
 * portability, article 20). Builds a ZIP with:
 *   - petly-id-data.json: the account and every tag the user owns, all fields
 *   - photos/CODE.jpg: the photo of each tag that has one
 * The password hash is left out: it is a one-way code, useless to the user and better
 * never leaving the database. The internal user id is left out too.
 *
 * When the app starts storing something new about a user, add it here.
 */
@Service
@Transactional(readOnly = true)
public class DataExportService {

    static final String JSON_NAME = "petly-id-data.json";

    private final PetRepository pets;
    private final PetPhotoRepository photos;
    private final ObjectMapper json = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    public DataExportService(PetRepository pets, PetPhotoRepository photos) {
        this.pets = pets;
        this.photos = photos;
    }

    public byte[] exportZip(AppUser me) {
        Map<String, Object> account = new LinkedHashMap<>();
        account.put("email", me.getEmail());
        account.put("role", me.getRole().name());
        account.put("createdAt", text(me.getCreatedAt()));
        account.put("language", me.getLanguage());

        Map<String, byte[]> photoFiles = new LinkedHashMap<>();
        List<Map<String, Object>> tags = new ArrayList<>();
        for (Pet pet : pets.findByOwnerOrderByPetNameAsc(me)) {
            Optional<PetPhoto> photo = photos.findById(pet.getCode());
            String photoFile = photo.map(p -> "photos/" + pet.getCode() + ".jpg").orElse(null);
            photo.ifPresent(p -> photoFiles.put(photoFile, p.getContent()));

            Map<String, Object> tag = new LinkedHashMap<>();
            tag.put("code", pet.getCode());
            tag.put("status", pet.getStatus().name());
            tag.put("petName", pet.getPetName());
            tag.put("species", pet.getSpecies() == null ? null : pet.getSpecies().name());
            tag.put("breed", pet.getBreed());
            tag.put("description", pet.getDescription());
            tag.put("background", pet.getBackground().name());
            tag.put("contactName", pet.getContactName());
            tag.put("showContactName", pet.isShowContactName());
            tag.put("contactPhone", pet.getContactPhone());
            tag.put("showContactPhone", pet.isShowContactPhone());
            tag.put("contactEmail", pet.getContactEmail());
            tag.put("showContactEmail", pet.isShowContactEmail());
            tag.put("contactAddress", pet.getContactAddress());
            tag.put("showContactAddress", pet.isShowContactAddress());
            tag.put("photo", photoFile);
            tag.put("photoUploadedAt", photo.map(p -> text(p.getUploadedAt())).orElse(null));
            tag.put("createdAt", text(pet.getCreatedAt()));
            tag.put("updatedAt", text(pet.getUpdatedAt()));
            tags.add(tag);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("about", "Everything Petly ID stores about you (exported " + text(Instant.now()) + ")."
                + " Login attempts are deleted after 15 minutes and are not included.");
        data.put("account", account);
        data.put("tags", tags);

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry(JSON_NAME));
            zip.write(json.writeValueAsBytes(data));
            zip.closeEntry();
            for (Map.Entry<String, byte[]> file : photoFiles.entrySet()) {
                zip.putNextEntry(new ZipEntry(file.getKey()));
                zip.write(file.getValue());
                zip.closeEntry();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    private static String text(Instant instant) {
        return instant == null ? null : instant.toString();
    }
}
