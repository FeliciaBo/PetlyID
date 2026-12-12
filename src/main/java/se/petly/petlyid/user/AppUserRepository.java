package se.petly.petlyid.user;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {

    Optional<AppUser> findByEmailIgnoreCase(String email);

    Optional<AppUser> findByPublicId(UUID publicId);

    boolean existsByEmailIgnoreCase(String email);

    List<AppUser> findByEnabledTrueOrderByEmailAsc();

    /** Users an admin removed before this time: RetentionJobs deletes them. */
    List<AppUser> findByEnabledFalseAndDisabledAtBefore(Instant before);

    /**
     * Saves the SV | EN choice. A direct update, so it doesn't raise the user's version:
     * switching language never makes an admin's open "change role" form stale.
     */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("update AppUser u set u.language = :language where lower(u.email) = lower(:email)")
    int updateLanguage(@Param("email") String email, @Param("language") String language);
}
