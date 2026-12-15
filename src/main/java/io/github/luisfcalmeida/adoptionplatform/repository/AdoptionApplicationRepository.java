package io.github.luisfcalmeida.adoptionplatform.repository;

import io.github.luisfcalmeida.adoptionplatform.entity.AdoptionApplication;
import io.github.luisfcalmeida.adoptionplatform.entity.Animal;
import io.github.luisfcalmeida.adoptionplatform.enums.ApplicationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface AdoptionApplicationRepository extends JpaRepository<AdoptionApplication, Long> {

    List<AdoptionApplication> findByAnimalAndStatus(Animal animal, ApplicationStatus status);

    List<AdoptionApplication> findByAnimalOrderByCreatedAtDesc(Animal animal);

    List<AdoptionApplication> findByAnimalAndStatusOrderByCreatedAtDesc(Animal animal, ApplicationStatus status);

    boolean existsByAnimalId(Long animalId);

    // The animal and its association in the same query, instead of extra queries per application.
    @EntityGraph(attributePaths = {"animal", "animal.association"})
    Page<AdoptionApplication> findByAnimalAssociationId(Long associationId, Pageable pageable);

    @EntityGraph(attributePaths = {"animal", "animal.association"})
    Page<AdoptionApplication> findByAnimalAssociationIdAndStatus(Long associationId, ApplicationStatus status, Pageable pageable);

    boolean existsByAnimalAndApplicantEmailIgnoreCaseAndStatus(Animal animal, String applicantEmail, ApplicationStatus status);

    /** Deletes the decided (approved or rejected) applications reviewed before the cutoff; returns how many. */
    @Modifying
    @Query("delete from AdoptionApplication a where a.status <> :pending and a.reviewedAt < :cutoff")
    int deleteDecidedBefore(@Param("cutoff") Instant cutoff, @Param("pending") ApplicationStatus pending);

}
