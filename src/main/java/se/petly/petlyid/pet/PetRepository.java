package se.petly.petlyid.pet;

import org.springframework.data.jpa.repository.JpaRepository;
import se.petly.petlyid.user.AppUser;

import java.util.List;

public interface PetRepository extends JpaRepository<Pet, String> {

    List<Pet> findByOwnerOrderByPetNameAsc(AppUser owner);

    List<Pet> findAllByOrderByCodeAsc();

    List<Pet> findByOwnerIsNullOrderByCodeAsc();
}
