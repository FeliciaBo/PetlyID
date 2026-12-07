package se.petly.petlyid.pet;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * The photo shown on a tag page. Kept apart from Pet so pages that list pets never load
 * the picture bytes. Always a small JPEG made by PhotoProcessor, never the original upload.
 */
@Entity
@Table(name = "pet_photo")
public class PetPhoto {

    @Id
    @Column(name = "pet_code", length = 32)
    private String petCode;

    @Column(nullable = false)
    private byte[] content;

    @Column(nullable = false)
    private Instant uploadedAt;

    protected PetPhoto() {
        // for JPA
    }

    public PetPhoto(String petCode) {
        this.petCode = petCode;
    }

    public void replace(byte[] jpeg) {
        this.content = jpeg;
        this.uploadedAt = Instant.now();
    }

    public String getPetCode() { return petCode; }
    public byte[] getContent() { return content; }
    public Instant getUploadedAt() { return uploadedAt; }

    /** Changes with every upload, so browsers fetch the new photo instead of a cached one. */
    public long getVersionTag() { return uploadedAt.toEpochMilli(); }
}
