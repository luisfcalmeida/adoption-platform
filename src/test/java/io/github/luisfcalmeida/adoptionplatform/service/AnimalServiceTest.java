package io.github.luisfcalmeida.adoptionplatform.service;

import io.github.luisfcalmeida.adoptionplatform.dto.CreateAnimalRequest;
import io.github.luisfcalmeida.adoptionplatform.dto.UpdateAdoptionStatusRequest;
import io.github.luisfcalmeida.adoptionplatform.dto.UpdateAnimalRequest;
import io.github.luisfcalmeida.adoptionplatform.entity.Animal;
import io.github.luisfcalmeida.adoptionplatform.entity.Association;
import io.github.luisfcalmeida.adoptionplatform.enums.AdoptionStatus;
import io.github.luisfcalmeida.adoptionplatform.enums.AnimalSex;
import io.github.luisfcalmeida.adoptionplatform.enums.AnimalSize;
import io.github.luisfcalmeida.adoptionplatform.enums.AnimalSpecies;
import io.github.luisfcalmeida.adoptionplatform.exception.BusinessRuleException;
import io.github.luisfcalmeida.adoptionplatform.exception.ResourceNotFoundException;
import io.github.luisfcalmeida.adoptionplatform.repository.AnimalRepository;
import io.github.luisfcalmeida.adoptionplatform.repository.AssociationRepository;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AnimalServiceTest {

    private static final Long ANIMAL_ID = 1L;

    @Mock
    private AnimalRepository animalRepository;

    @Mock
    private AssociationRepository associationRepository;

    @Mock
    private AdoptionApplicationService adoptionApplicationService;

    @InjectMocks
    private AnimalService service;

    @Nested
    class FindPage {

        @Test
        void asksForTheRequestedPageSortedById() {
            Page<Animal> page = Page.empty();
            when(animalRepository.findAll(PageRequest.of(2, 10, Sort.by("id")))).thenReturn(page);

            assertThat(service.findPage(2, 10)).isSameAs(page);
        }
    }

    private void returnSavedEntity() {
        when(animalRepository.save(any(Animal.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Nested
    class Create {

        private final CreateAnimalRequest request = new CreateAnimalRequest("Buddy", "Friendly", "/images/buddy.jpg",
                AnimalSpecies.DOG, AnimalSize.MEDIUM, AnimalSex.MALE, LocalDate.of(2020, 5, 1), 7L);

        @Test
        void savesAnAvailableAnimalForTheAssociation() {
            Association association = new Association();
            when(associationRepository.findById(7L)).thenReturn(Optional.of(association));
            returnSavedEntity();

            Animal result = service.create(request);

            assertThat(result.getName()).isEqualTo("Buddy");
            assertThat(result.getSpecies()).isEqualTo(AnimalSpecies.DOG);
            assertThat(result.getBirthDate()).isEqualTo(LocalDate.of(2020, 5, 1));
            assertThat(result.getAssociation()).isSameAs(association);
            assertThat(result.getAdoptionStatus()).isEqualTo(AdoptionStatus.AVAILABLE);
            verify(animalRepository).save(result);
        }

        @Test
        void throwsResourceNotFoundWhenTheAssociationDoesNotExist() {
            when(associationRepository.findById(7L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.create(request))
                    .isInstanceOf(ResourceNotFoundException.class)
                    .hasMessage("Association not found with id 7");

            verify(animalRepository, never()).save(any());
        }
    }

    @Nested
    class Update {

        private final UpdateAnimalRequest request = new UpdateAnimalRequest("Max", null, null,
                AnimalSpecies.CAT, null, AnimalSex.FEMALE, null);

        @Test
        void replacesEveryFieldIncludingClearingOmittedOnes() {
            Animal animal = new Animal("Buddy", "Friendly", "/images/buddy.jpg", AnimalSpecies.DOG,
                    AnimalSize.MEDIUM, AnimalSex.MALE, LocalDate.of(2020, 5, 1), new Association());
            when(animalRepository.findById(ANIMAL_ID)).thenReturn(Optional.of(animal));
            returnSavedEntity();

            Optional<Animal> result = service.update(ANIMAL_ID, request);

            assertThat(result).containsSame(animal);
            assertThat(animal.getName()).isEqualTo("Max");
            assertThat(animal.getSpecies()).isEqualTo(AnimalSpecies.CAT);
            assertThat(animal.getSex()).isEqualTo(AnimalSex.FEMALE);
            assertThat(animal.getDescription()).isNull();
            assertThat(animal.getPhotoUrl()).isNull();
            assertThat(animal.getSize()).isNull();
            assertThat(animal.getBirthDate()).isNull();
            verify(animalRepository).save(animal);
        }

        @Test
        void returnsEmptyWhenTheAnimalDoesNotExist() {
            when(animalRepository.findById(ANIMAL_ID)).thenReturn(Optional.empty());

            assertThat(service.update(ANIMAL_ID, request)).isEmpty();
            verify(animalRepository, never()).save(any());
        }
    }

    @Nested
    class UpdateAdoptionStatus {

        // Rule 4: marking an animal ADOPTED goes through the same logic as approving an application.
        @Test
        void adoptedDelegatesToMarkAnimalAsAdopted() {
            Animal animal = new Animal();
            when(animalRepository.findById(ANIMAL_ID)).thenReturn(Optional.of(animal));

            Optional<Animal> result = service.updateAdoptionStatus(ANIMAL_ID, new UpdateAdoptionStatusRequest(AdoptionStatus.ADOPTED));

            assertThat(result).containsSame(animal);
            verify(adoptionApplicationService).markAnimalAsAdopted(animal);
            verify(animalRepository, never()).save(any());
        }

        @Test
        void availableJustChangesTheStatus() {
            Animal animal = new Animal();
            animal.setAdoptionStatus(AdoptionStatus.ADOPTED);
            when(animalRepository.findById(ANIMAL_ID)).thenReturn(Optional.of(animal));

            service.updateAdoptionStatus(ANIMAL_ID, new UpdateAdoptionStatusRequest(AdoptionStatus.AVAILABLE));

            assertThat(animal.getAdoptionStatus()).isEqualTo(AdoptionStatus.AVAILABLE);
            verify(animalRepository).save(animal);
            verify(adoptionApplicationService, never()).markAnimalAsAdopted(any());
        }

        @Test
        void returnsEmptyWhenTheAnimalDoesNotExist() {
            when(animalRepository.findById(ANIMAL_ID)).thenReturn(Optional.empty());

            assertThat(service.updateAdoptionStatus(ANIMAL_ID, new UpdateAdoptionStatusRequest(AdoptionStatus.ADOPTED))).isEmpty();
            verify(adoptionApplicationService, never()).markAnimalAsAdopted(any());
        }
    }

    @Nested
    class Delete {

        @Test
        void deletesAnimalWithoutApplications() {
            when(animalRepository.existsById(ANIMAL_ID)).thenReturn(true);
            when(adoptionApplicationService.hasApplications(ANIMAL_ID)).thenReturn(false);

            boolean result = service.delete(ANIMAL_ID);

            assertThat(result).isTrue();
            verify(animalRepository).deleteById(ANIMAL_ID);
        }

        @Test
        void throwsBusinessRuleExceptionWhenAnimalHasApplications() {
            when(animalRepository.existsById(ANIMAL_ID)).thenReturn(true);
            when(adoptionApplicationService.hasApplications(ANIMAL_ID)).thenReturn(true);

            assertThatThrownBy(() -> service.delete(ANIMAL_ID))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessage("Animal with id 1 has adoption applications and cannot be deleted.");

            verify(animalRepository, never()).deleteById(any());
        }

        @Test
        void returnsFalseWhenAnimalDoesNotExist() {
            when(animalRepository.existsById(ANIMAL_ID)).thenReturn(false);

            boolean result = service.delete(ANIMAL_ID);

            assertThat(result).isFalse();
            verify(adoptionApplicationService, never()).hasApplications(any());
            verify(animalRepository, never()).deleteById(any());
        }
    }
}
