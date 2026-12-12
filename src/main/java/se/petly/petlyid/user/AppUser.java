package se.petly.petlyid.user;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "app_user")
public class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Random id used in admin links instead of {@link #id}, which counts up and would show
     * how many users there are. Never shown as text, never changes.
     */
    @Column(name = "public_id", nullable = false, unique = true, updatable = false)
    private UUID publicId = UUID.randomUUID();

    /** Raised by 1 on every update; an update based on an older version is refused. */
    @Version
    @Column(nullable = false)
    private Long version;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    @Column(nullable = false)
    private Instant createdAt;

    /**
     * A user removed by an admin is first disabled: they can't log in. After a while
     * (app.retention.removed-user-days) the row itself is deleted by RetentionJobs.
     */
    @Column(nullable = false)
    private Boolean enabled = Boolean.TRUE;

    /** When an admin removed (disabled) the user. Null while the user is enabled. */
    private Instant disabledAt;

    /** True after an admin reset the password: the user must choose a new one before anything else. */
    @Column(nullable = false)
    private Boolean mustChangePassword = Boolean.FALSE;

    /** "sv" or "en", chosen with the SV | EN switch. Null = never chosen (Swedish). */
    @Column(length = 2)
    private String language;

    protected AppUser() {
        // for JPA
    }

    public AppUser(String email, String passwordHash, Role role) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    public boolean isEnabled() {
        return Boolean.TRUE.equals(enabled);
    }

    public void disable() {
        enabled = Boolean.FALSE;
        disabledAt = Instant.now();
    }

    /** Replaces the stored hash. The caller has already checked the current password. */
    public void changePasswordHash(String newPasswordHash) {
        this.passwordHash = newPasswordHash;
        this.mustChangePassword = Boolean.FALSE;
    }

    /** An admin set a temporary password; the user must change it at their next login. */
    public void resetToTemporaryPassword(String temporaryPasswordHash) {
        this.passwordHash = temporaryPasswordHash;
        this.mustChangePassword = Boolean.TRUE;
    }

    public boolean isMustChangePassword() {
        return Boolean.TRUE.equals(mustChangePassword);
    }

    public Long getId() { return id; }
    public UUID getPublicId() { return publicId; }
    public Long getVersion() { return version; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }
    public Instant getCreatedAt() { return createdAt; }
    public String getLanguage() { return language; }
    public Instant getDisabledAt() { return disabledAt; }
}
