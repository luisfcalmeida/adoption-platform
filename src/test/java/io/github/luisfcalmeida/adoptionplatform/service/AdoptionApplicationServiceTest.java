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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdoptionApplicationServiceTest {

    private static final Long ANIMAL_ID = 1L;
    private static final Long APPLICATION_ID = 10L;

    @Mock
    private AdoptionApplicationRepository adoptionApplicationRepository;

    @Mock
    private AnimalRepository animalRepository;

    @Mock
    private EntityManager entityManager;

    @InjectMocks
    private AdoptionApplicationService service;

    private Animal animal;

    @BeforeEach
    void setUp() {
        animal = new Animal();
        animal.setName("Buddy");
    }

    private AdoptionApplication applicationWithStatus(ApplicationStatus status) {
        AdoptionApplication application =
                new AdoptionApplication(animal, "Ana Silva", "ana@example.com", null, "I have a big garden.");
        application.setStatus(status);
        return application;
    }

    private void returnSavedEntity() {
        when(adoptionApplicationRepository.save(any(AdoptionApplication.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Nested
    class Submit {

        private final CreateApplicationRequest request = new CreateApplicationRequest(
                "Ana Silva", "ana@example.com", "912345678", "I have a big garden.");

        @Test
        void savesPendingApplicationWhenAnimalIsAvailable() {
            when(animalRepository.findById(ANIMAL_ID)).thenReturn(Optional.of(animal));
            returnSavedEntity();

            AdoptionApplication result = service.submit(request, ANIMAL_ID);

            verify(entityManager).lock(animal, LockModeType.OPTIMISTIC_FORCE_INCREMENT);
            assertThat(result.getStatus()).isEqualTo(ApplicationStatus.PENDING);
            assertThat(result.getAnimal()).isSameAs(animal);
            assertThat(result.getApplicantName()).isEqualTo("Ana Silva");
            assertThat(result.getApplicantEmail()).isEqualTo("ana@example.com");
            assertThat(result.getApplicantPhone()).isEqualTo("912345678");
            assertThat(result.getMessage()).isEqualTo("I have a big garden.");
            verify(adoptionApplicationRepository).save(result);
        }

        @Test
        void throwsBusinessRuleExceptionWhenSameEmailAlreadyHasPendingApplication() {
            when(animalRepository.findById(ANIMAL_ID)).thenReturn(Optional.of(animal));
            when(adoptionApplicationRepository.existsByAnimalAndApplicantEmailIgnoreCaseAndStatus(
                    animal, "ana@example.com", ApplicationStatus.PENDING)).thenReturn(true);

            assertThatThrownBy(() -> service.submit(request, ANIMAL_ID))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessage("There is already a pending application with this email for animal with id 1.")
                    .message().doesNotContain("ana@example.com");

            verify(entityManager, never()).lock(any(), any());

            verify(adoptionApplicationRepository, never()).save(any());
        }

        @Test
        void newApplicationIsNotReviewedYet() {
            when(animalRepository.findById(ANIMAL_ID)).thenReturn(Optional.of(animal));
            returnSavedEntity();

            AdoptionApplication result = service.submit(request, ANIMAL_ID);

            assertThat(result.getReviewedAt()).isNull();
        }

        // Rule 1: an application can only be submitted to an AVAILABLE animal.
        @Test
        void throwsBusinessRuleExceptionWhenAnimalIsAdopted() {
            animal.setAdoptionStatus(AdoptionStatus.ADOPTED);
            when(animalRepository.findById(ANIMAL_ID)).thenReturn(Optional.of(animal));

            assertThatThrownBy(() -> service.submit(request, ANIMAL_ID))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessage("Animal with id 1 is not available for adoption.");

            verify(entityManager, never()).lock(any(), any());

            verify(adoptionApplicationRepository, never()).save(any());
        }

        @Test
        void throwsResourceNotFoundExceptionWhenAnimalDoesNotExist() {
            when(animalRepository.findById(ANIMAL_ID)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.submit(request, ANIMAL_ID))
                    .isInstanceOf(ResourceNotFoundException.class)
                    .hasMessage("Animal not found with id 1");

            verify(adoptionApplicationRepository, never()).save(any());
        }
    }

    @Nested
    class FindByAnimal {

        @Test
        void returnsAllApplicationsWhenStatusIsNull() {
            AdoptionApplication pending = applicationWithStatus(ApplicationStatus.PENDING);
            AdoptionApplication rejected = applicationWithStatus(ApplicationStatus.REJECTED);
            when(animalRepository.findById(ANIMAL_ID)).thenReturn(Optional.of(animal));
            when(adoptionApplicationRepository.findByAnimalOrderByCreatedAtDesc(animal))
                    .thenReturn(List.of(pending, rejected));

            List<AdoptionApplication> result = service.findByAnimal(ANIMAL_ID, null);

            assertThat(result).containsExactly(pending, rejected);
        }

        @Test
        void returnsOnlyApplicationsWithGivenStatus() {
            AdoptionApplication pending = applicationWithStatus(ApplicationStatus.PENDING);
            when(animalRepository.findById(ANIMAL_ID)).thenReturn(Optional.of(animal));
            when(adoptionApplicationRepository.findByAnimalAndStatusOrderByCreatedAtDesc(animal, ApplicationStatus.PENDING))
                    .thenReturn(List.of(pending));

            List<AdoptionApplication> result = service.findByAnimal(ANIMAL_ID, ApplicationStatus.PENDING);

            assertThat(result).containsExactly(pending);
            verify(adoptionApplicationRepository, never()).findByAnimalOrderByCreatedAtDesc(any());
        }

        @Test
        void returnsEmptyListWhenAnimalHasNoApplications() {
            when(animalRepository.findById(ANIMAL_ID)).thenReturn(Optional.of(animal));
            when(adoptionApplicationRepository.findByAnimalOrderByCreatedAtDesc(animal)).thenReturn(List.of());

            List<AdoptionApplication> result = service.findByAnimal(ANIMAL_ID, null);

            assertThat(result).isEmpty();
        }

        @Test
        void throwsResourceNotFoundExceptionWhenAnimalDoesNotExist() {
            when(animalRepository.findById(ANIMAL_ID)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.findByAnimal(ANIMAL_ID, null))
                    .isInstanceOf(ResourceNotFoundException.class)
                    .hasMessage("Animal not found with id 1");
        }
    }

    @Nested
    class HasApplications {

        @Test
        void returnsTrueWhenAnimalHasApplications() {
            when(adoptionApplicationRepository.existsByAnimalId(ANIMAL_ID)).thenReturn(true);

            assertThat(service.hasApplications(ANIMAL_ID)).isTrue();
        }

        @Test
        void returnsFalseWhenAnimalHasNoApplications() {
            when(adoptionApplicationRepository.existsByAnimalId(ANIMAL_ID)).thenReturn(false);

            assertThat(service.hasApplications(ANIMAL_ID)).isFalse();
        }
    }

    @Nested
    class Approve {

        // Rule 3: approving sets the application to APPROVED, the animal to ADOPTED
        // and rejects the animal's other pending applications.
        @Test
        void approvesApplicationAdoptsAnimalAndRejectsOtherPendingApplications() {
            AdoptionApplication application = applicationWithStatus(ApplicationStatus.PENDING);
            AdoptionApplication otherPending = applicationWithStatus(ApplicationStatus.PENDING);
            when(adoptionApplicationRepository.findById(APPLICATION_ID)).thenReturn(Optional.of(application));
            when(adoptionApplicationRepository.findByAnimalAndStatus(animal, ApplicationStatus.PENDING))
                    .thenReturn(List.of(otherPending));

            AdoptionApplication result = service.approve(APPLICATION_ID);

            assertThat(result.getStatus()).isEqualTo(ApplicationStatus.APPROVED);
            assertThat(result.getReviewedAt()).isNotNull();
            assertThat(animal.getAdoptionStatus()).isEqualTo(AdoptionStatus.ADOPTED);
            assertThat(otherPending.getStatus()).isEqualTo(ApplicationStatus.REJECTED);
            assertThat(otherPending.getReviewedAt()).isNotNull();
            verify(adoptionApplicationRepository).save(application);
            verify(animalRepository).save(animal);
            verify(adoptionApplicationRepository).save(otherPending);
        }

        // Rule 2: only a PENDING application can change status.
        @Test
        void throwsBusinessRuleExceptionWhenApplicationIsNotPending() {
            AdoptionApplication application = applicationWithStatus(ApplicationStatus.REJECTED);
            when(adoptionApplicationRepository.findById(APPLICATION_ID)).thenReturn(Optional.of(application));

            assertThatThrownBy(() -> service.approve(APPLICATION_ID))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessage("Application with id 10 is not pending.");

            assertThat(application.getStatus()).isEqualTo(ApplicationStatus.REJECTED);
            assertThat(application.getReviewedAt()).isNull();
            assertThat(animal.getAdoptionStatus()).isEqualTo(AdoptionStatus.AVAILABLE);
            verify(adoptionApplicationRepository, never()).save(any());
            verify(animalRepository, never()).save(any());
        }

        @Test
        void throwsResourceNotFoundExceptionWhenApplicationDoesNotExist() {
            when(adoptionApplicationRepository.findById(APPLICATION_ID)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.approve(APPLICATION_ID))
                    .isInstanceOf(ResourceNotFoundException.class)
                    .hasMessage("Application not found with id 10");

            verify(animalRepository, never()).save(any());
        }
    }

    @Nested
    class Reject {

        @Test
        void rejectsPendingApplicationAndLeavesAnimalAvailable() {
            AdoptionApplication application = applicationWithStatus(ApplicationStatus.PENDING);
            when(adoptionApplicationRepository.findById(APPLICATION_ID)).thenReturn(Optional.of(application));
            returnSavedEntity();

            AdoptionApplication result = service.reject(APPLICATION_ID);

            assertThat(result.getStatus()).isEqualTo(ApplicationStatus.REJECTED);
            assertThat(result.getReviewedAt()).isNotNull();
            assertThat(animal.getAdoptionStatus()).isEqualTo(AdoptionStatus.AVAILABLE);
            verify(adoptionApplicationRepository).save(application);
            verify(animalRepository, never()).save(any());
        }

        // Rule 2: only a PENDING application can change status.
        @Test
        void throwsBusinessRuleExceptionWhenApplicationIsNotPending() {
            AdoptionApplication application = applicationWithStatus(ApplicationStatus.APPROVED);
            when(adoptionApplicationRepository.findById(APPLICATION_ID)).thenReturn(Optional.of(application));

            assertThatThrownBy(() -> service.reject(APPLICATION_ID))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessage("Application with id 10 is not pending.");

            assertThat(application.getStatus()).isEqualTo(ApplicationStatus.APPROVED);
            verify(adoptionApplicationRepository, never()).save(any());
        }

        @Test
        void throwsResourceNotFoundExceptionWhenApplicationDoesNotExist() {
            when(adoptionApplicationRepository.findById(APPLICATION_ID)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.reject(APPLICATION_ID))
                    .isInstanceOf(ResourceNotFoundException.class)
                    .hasMessage("Application not found with id 10");
        }
    }

    @Nested
    class MarkAnimalAsAdopted {

        // Rule 4: PATCH /api/animals/{id}/status with ADOPTED reuses this method,
        // so the animal is adopted and every pending application is rejected.
        @Test
        void adoptsAnimalAndRejectsAllPendingApplications() {
            AdoptionApplication first = applicationWithStatus(ApplicationStatus.PENDING);
            AdoptionApplication second = applicationWithStatus(ApplicationStatus.PENDING);
            when(adoptionApplicationRepository.findByAnimalAndStatus(animal, ApplicationStatus.PENDING))
                    .thenReturn(List.of(first, second));

            service.markAnimalAsAdopted(animal);

            assertThat(animal.getAdoptionStatus()).isEqualTo(AdoptionStatus.ADOPTED);
            assertThat(first.getStatus()).isEqualTo(ApplicationStatus.REJECTED);
            assertThat(second.getStatus()).isEqualTo(ApplicationStatus.REJECTED);
            assertThat(first.getReviewedAt()).isNotNull();
            assertThat(second.getReviewedAt()).isNotNull();
            verify(animalRepository).save(animal);
            verify(adoptionApplicationRepository).save(first);
            verify(adoptionApplicationRepository).save(second);
        }

        @Test
        void adoptsAnimalWhenThereAreNoPendingApplications() {
            when(adoptionApplicationRepository.findByAnimalAndStatus(animal, ApplicationStatus.PENDING))
                    .thenReturn(List.of());

            service.markAnimalAsAdopted(animal);

            assertThat(animal.getAdoptionStatus()).isEqualTo(AdoptionStatus.ADOPTED);
            verify(animalRepository).save(animal);
            verify(adoptionApplicationRepository, never()).save(any());
        }
    }
}
