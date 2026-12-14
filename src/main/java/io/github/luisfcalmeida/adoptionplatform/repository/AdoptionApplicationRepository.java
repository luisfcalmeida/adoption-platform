package io.github.luisfcalmeida.adoptionplatform.repository;

import io.github.luisfcalmeida.adoptionplatform.entity.AdoptionApplication;
import io.github.luisfcalmeida.adoptionplatform.entity.Animal;
import io.github.luisfcalmeida.adoptionplatform.enums.ApplicationStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AdoptionApplicationRepository extends JpaRepository<AdoptionApplication, Long> {

    List<AdoptionApplication> findByAnimalAndStatus(Animal animal, ApplicationStatus status);

    List<AdoptionApplication> findByAnimalOrderByCreatedAtDesc(Animal animal);

    List<AdoptionApplication> findByAnimalAndStatusOrderByCreatedAtDesc(Animal animal, ApplicationStatus status);

    boolean existsByAnimalId(Long animalId);

    boolean existsByAnimalAndApplicantEmailIgnoreCaseAndStatus(Animal animal, String applicantEmail, ApplicationStatus status);

}
