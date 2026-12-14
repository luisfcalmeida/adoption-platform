package io.github.luisfcalmeida.adoptionplatform.service;

import io.github.luisfcalmeida.adoptionplatform.dto.CreateApplicationRequest;
import io.github.luisfcalmeida.adoptionplatform.entity.AdoptionApplication;
import io.github.luisfcalmeida.adoptionplatform.entity.Animal;
import io.github.luisfcalmeida.adoptionplatform.enums.AdoptionStatus;
import io.github.luisfcalmeida.adoptionplatform.enums.ApplicationStatus;
import io.github.luisfcalmeida.adoptionplatform.exception.BusinessRuleException;
import io.github.luisfcalmeida.adoptionplatform.exception.ResourceNotFoundException;
import io.github.luisfcalmeida.adoptionplatform.repository.AdoptionApplicationRepository;
import io.github.luisfcalmeida.adoptionplatform.repository.AnimalRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class AdoptionApplicationService {

    private final AdoptionApplicationRepository adoptionApplicationRepository;
    private final AnimalRepository animalRepository;
    private final EntityManager entityManager;

    public AdoptionApplicationService(AdoptionApplicationRepository adoptionApplicationRepository, AnimalRepository animalRepository,
                                      EntityManager entityManager) {
        this.adoptionApplicationRepository = adoptionApplicationRepository;
        this.animalRepository = animalRepository;
        this.entityManager = entityManager;
    }

    @Transactional
    public AdoptionApplication submit(CreateApplicationRequest request, Long animalId) {
        Optional<Animal> optionalAnimal = animalRepository.findById(animalId);

        if (optionalAnimal.isEmpty()) {
            throw new ResourceNotFoundException("Animal not found with id " + animalId);
        }

        Animal animal = optionalAnimal.get();

        if (animal.getAdoptionStatus() != AdoptionStatus.AVAILABLE) {
            throw new BusinessRuleException("Animal with id " + animalId + " is not available for adoption.");
        }

        if (adoptionApplicationRepository.existsByAnimalAndApplicantEmailIgnoreCaseAndStatus(
                animal, request.applicantEmail(), ApplicationStatus.PENDING)) {
            throw new BusinessRuleException("There is already a pending application with this email for animal with id " + animalId + ".");
        }

        // Only now that the application will be saved: increment the animal's version at commit. If the animal was
        // adopted since it was read above, the version check fails and this submission is rolled back (409).
        // Locking after the checks (not when loading) avoids a Hibernate warning when a refused submission rolls back.
        entityManager.lock(animal, LockModeType.OPTIMISTIC_FORCE_INCREMENT);

        AdoptionApplication adoptionApplication = new AdoptionApplication(
                animal,
                request.applicantName(),
                request.applicantEmail(),
                request.applicantPhone(),
                request.message()
        );

        return adoptionApplicationRepository.save(adoptionApplication);
    }

    public List<AdoptionApplication> findByAnimal(Long animalId, ApplicationStatus status) {
        Animal animal = animalRepository.findById(animalId)
                .orElseThrow(() -> new ResourceNotFoundException("Animal not found with id " + animalId));

        if (status == null) {
            return adoptionApplicationRepository.findByAnimalOrderByCreatedAtDesc(animal);
        }

        return adoptionApplicationRepository.findByAnimalAndStatusOrderByCreatedAtDesc(animal, status);
    }

    public boolean hasApplications(Long animalId) {
        return adoptionApplicationRepository.existsByAnimalId(animalId);
    }

    private AdoptionApplication findPendingApplication(Long applicationId) {
        Optional<AdoptionApplication> optionalApplication = adoptionApplicationRepository.findById(applicationId);

        if (optionalApplication.isEmpty()) {
            throw new ResourceNotFoundException("Application not found with id " + applicationId);
        }

        AdoptionApplication application = optionalApplication.get();

        if (application.getStatus() != ApplicationStatus.PENDING) {
            throw new BusinessRuleException("Application with id " + applicationId + " is not pending.");
        }

        return application;
    }

    @Transactional
    public AdoptionApplication approve(Long applicationId) {
        AdoptionApplication application = findPendingApplication(applicationId);

        application.review(ApplicationStatus.APPROVED);
        adoptionApplicationRepository.save(application);

        markAnimalAsAdopted(application.getAnimal());

        return application;
    }

    @Transactional
    public AdoptionApplication reject(Long applicationId) {
        AdoptionApplication application = findPendingApplication(applicationId);

        application.review(ApplicationStatus.REJECTED);

        return adoptionApplicationRepository.save(application);
    }

    @Transactional
    public void markAnimalAsAdopted(Animal animal) {
        animal.setAdoptionStatus(AdoptionStatus.ADOPTED);
        animalRepository.save(animal);

        List<AdoptionApplication> pendingApplications =
                adoptionApplicationRepository.findByAnimalAndStatus(animal, ApplicationStatus.PENDING);

        for (AdoptionApplication pendingApplication : pendingApplications) {
            pendingApplication.review(ApplicationStatus.REJECTED);
            adoptionApplicationRepository.save(pendingApplication);
        }
    }
}