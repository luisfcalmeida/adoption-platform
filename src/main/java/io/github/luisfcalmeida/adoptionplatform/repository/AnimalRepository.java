package io.github.luisfcalmeida.adoptionplatform.repository;

import io.github.luisfcalmeida.adoptionplatform.entity.Animal;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface AnimalRepository extends JpaRepository<Animal, Long> {

    /**
     * Loads the animal and increments its version when the transaction commits, even if nothing else changes.
     * Used when submitting an application: if the animal is adopted at the same moment, one of the two
     * transactions fails on the version check instead of leaving a PENDING application on an ADOPTED animal.
     */
    @Lock(LockModeType.OPTIMISTIC_FORCE_INCREMENT)
    Optional<Animal> findWithVersionIncrementById(Long id);

}
