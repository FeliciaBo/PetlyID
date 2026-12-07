package se.petly.petlyid.pet;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import se.petly.petlyid.user.AppUser;

import java.time.Instant;
import java.util.List;

public interface PetRepository extends JpaRepository<Pet, String> {

    List<Pet> findByOwnerOrderByPetNameAsc(AppUser owner);

    List<Pet> findByStatusOrderByCodeAsc(PetStatus status);

    /** Every tag, any status, one page at a time (for the static archive). Slice = no count query. */
    Slice<Pet> findAllBy(Pageable pageable);

    /** Tags that can still be activated (for printing and the label printer export). */
    List<Pet> findByOwnerIsNullAndStatusOrderByCodeAsc(PetStatus status);

    /**
     * Sets the owner only if the tag has none and isn't retired, in one statement, so the
     * database decides who wins when two people claim at once. Returns 1 if claimed, 0 otherwise.
     * Bulk updates skip @PreUpdate and @Version, so updatedAt and version are set here.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Pet p set p.owner = :owner, p.updatedAt = :now, p.version = p.version + 1 "
            + "where p.code = :code and p.owner is null "
            + "and p.status = se.petly.petlyid.pet.PetStatus.ACTIVE")
    int claimIfUnowned(@Param("code") String code, @Param("owner") AppUser owner,
                       @Param("now") Instant now);
}
