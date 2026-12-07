package se.petly.petlyid.pet;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PetPhotoRepository extends JpaRepository<PetPhoto, String> {

    /** When the tag's photo was uploaded, without loading the picture itself (for building its URL). */
    @Query("select p.uploadedAt from PetPhoto p where p.petCode = :code")
    Optional<Instant> findUploadedAt(@Param("code") String code);

    /** Which of these tags have a photo (for the static archive, one query per page of tags). */
    @Query("select p.petCode from PetPhoto p where p.petCode in :codes")
    List<String> findCodesWithPhoto(@Param("codes") Collection<String> codes);
}
