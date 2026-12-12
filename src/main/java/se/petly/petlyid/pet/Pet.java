package se.petly.petlyid.pet;

import jakarta.persistence.*;
import org.springframework.data.domain.Persistable;
import se.petly.petlyid.user.AppUser;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * One physical QR tag and the pet it belongs to.
 * The code is printed in the QR (https://yourdomain/t/CODE) and never changes.
 * A tag without an owner is "not activated yet".
 */
@Entity
@Table(name = "pet")
public class Pet implements Persistable<String> {

    @Id
    @Column(length = 32)
    private String code;

    /**
     * The code is chosen by us, not the database, so Spring can't tell on its own whether
     * a Pet is new. This flag tells it: new pets are INSERTed (a duplicate code then fails
     * on the primary key) instead of silently overwriting an existing tag.
     */
    @Transient
    private Boolean newEntity = Boolean.TRUE;

    /** Raised by 1 on every update; an update based on an older version is refused. */
    @Version
    @Column(nullable = false)
    private Long version;

    /** Tags are retired, never deleted, so a printed code keeps working and is never reused. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PetStatus status = PetStatus.ACTIVE;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_id")
    private AppUser owner;

    private String petName;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private Species species;

    /** Behind the photo or cartoon. Null in the database means the default, PINK. */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private PictureBackground background;

    private String breed;

    @Column(length = 2000)
    private String description;

    private String contactName;
    private String contactPhone;
    private String contactEmail;

    /** Whether each contact detail is shown on the public tag page and in the static archive. */
    @Column(nullable = false)
    private boolean showContactName = true;
    @Column(nullable = false)
    private boolean showContactPhone = true;
    @Column(nullable = false)
    private boolean showContactEmail = false; // email is private unless the owner ticks it

    /**
     * When the owner reported the pet as lost; null when it isn't lost. While it is set, the
     * public tag page shows a clear "reported lost" banner to whoever scans the tag.
     */
    private Instant lostSince;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    protected Pet() {
        // for JPA
    }

    public Pet(String code) {
        this.code = code;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    @PostLoad
    @PostPersist
    void markNotNew() {
        newEntity = Boolean.FALSE;
    }

    @Override
    public String getId() { return code; }

    @Override
    public boolean isNew() { return newEntity; }

    public boolean isClaimed() {
        return owner != null;
    }

    public boolean isRetired() {
        return status == PetStatus.RETIRED;
    }

    /** Takes the tag out of use and unlinks its owner. The row (and its code) stays. */
    public void retire() {
        status = PetStatus.RETIRED;
        owner = null;
        lostSince = null;
    }

    /**
     * Unlinks the owner and clears everything they wrote, so the tag is like a new one and
     * whoever activates it next sees nothing of the old owner. Used when an owner deletes
     * their account, when an admin removes a user, and when an admin unlinks a tag.
     * The code and status stay, so the printed tag can be activated again.
     * (The photo lives in pet_photo and is deleted by the caller.)
     */
    public void eraseOwnerData() {
        owner = null;
        petName = null;
        species = null;
        breed = null;
        description = null;
        background = null;
        contactName = null;
        contactPhone = null;
        contactEmail = null;
        showContactName = true;
        showContactPhone = true;
        showContactEmail = false;
        lostSince = null;
        touch();
    }

    /** Marks the pet as changed now (e.g. a new photo), which also raises its version. */
    public void touch() {
        updatedAt = Instant.now();
    }

    // ---------- lost ----------

    public boolean isLost() {
        return lostSince != null;
    }

    /** Reports the pet as lost. Already lost: keeps the original date. */
    public void markLost() {
        if (lostSince == null) {
            lostSince = Instant.now();
            touch();
        }
    }

    /** The pet is home again: the tag page goes back to normal. */
    public void markFound() {
        if (lostSince != null) {
            lostSince = null;
            touch();
        }
    }

    public Instant getLostSince() { return lostSince; }

    /** The day it was reported lost, in Swedish time, for showing on pages. Null when not lost. */
    public LocalDate getLostDate() {
        return lostSince == null ? null : lostSince.atZone(ZoneId.of("Europe/Stockholm")).toLocalDate();
    }

    /** Which character picture the pages show: the species' own, or a paw print. */
    public String getCharacter() {
        return species == null ? "paw" : species.getCharacter();
    }

    /** Last update as a date in Swedish time, for showing on pages. */
    public LocalDate getUpdatedDate() {
        return updatedAt == null ? null : updatedAt.atZone(ZoneId.of("Europe/Stockholm")).toLocalDate();
    }

    // ---------- what the public tag page may show ----------
    // Public pages (tag.html, and through it the static archive) must use these, never the
    // plain contact getters, so a detail the owner hid is never rendered.

    public String getPublicContactName() { return showContactName ? contactName : null; }
    public String getPublicContactPhone() { return showContactPhone ? contactPhone : null; }
    public String getPublicContactEmail() { return showContactEmail ? contactEmail : null; }

    /** True if a finder can see at least one way to reach the owner. */
    public boolean hasPublicContact() {
        return getPublicContactPhone() != null || getPublicContactEmail() != null;
    }

    public String getCode() { return code; }
    public Long getVersion() { return version; }
    public PetStatus getStatus() { return status; }
    public AppUser getOwner() { return owner; }
    public void setOwner(AppUser owner) { this.owner = owner; }
    public String getPetName() { return petName; }
    public void setPetName(String petName) { this.petName = petName; }
    public Species getSpecies() { return species; }
    public PictureBackground getBackground() { return background == null ? PictureBackground.PINK : background; }
    public void setBackground(PictureBackground background) { this.background = background; }
    public void setSpecies(Species species) { this.species = species; }
    public String getBreed() { return breed; }
    public void setBreed(String breed) { this.breed = breed; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getContactName() { return contactName; }
    public void setContactName(String contactName) { this.contactName = contactName; }
    public String getContactPhone() { return contactPhone; }
    public void setContactPhone(String contactPhone) { this.contactPhone = contactPhone; }
    public String getContactEmail() { return contactEmail; }
    public void setContactEmail(String contactEmail) { this.contactEmail = contactEmail; }
    public boolean isShowContactName() { return showContactName; }
    public void setShowContactName(boolean showContactName) { this.showContactName = showContactName; }
    public boolean isShowContactPhone() { return showContactPhone; }
    public void setShowContactPhone(boolean showContactPhone) { this.showContactPhone = showContactPhone; }
    public boolean isShowContactEmail() { return showContactEmail; }
    public void setShowContactEmail(boolean showContactEmail) { this.showContactEmail = showContactEmail; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
