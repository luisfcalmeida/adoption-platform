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
import io.github.luisfcalmeida.adoptionplatform.exception.NotOwnerException;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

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
    private static final Long OWNER_ID = 7L;
    private static final Long OTHER_ASSOCIATION_ID = 8L;

    private static Association association(Long id) {
        Association association = new Association();
        ReflectionTestUtils.setField(association, "id", id);
        return association;
    }

    /** An animal of association {@link #OWNER_ID}. */
    private static Animal ownedAnimal() {
        Animal animal = new Animal("Buddy", "Friendly", "/images/buddy.jpg", AnimalSpecies.DOG,
                AnimalSize.MEDIUM, AnimalSex.MALE, LocalDate.of(2020, 5, 1), association(OWNER_ID));
        ReflectionTestUtils.setField(animal, "id", ANIMAL_ID);
        return animal;
    }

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
            when(animalRepository.findAll(org.mockito.ArgumentMatchers.<org.springframework.data.jpa.domain.Specification<Animal>>any(),
                    org.mockito.ArgumentMatchers.eq(PageRequest.of(2, 10, Sort.by("id"))))).thenReturn(page);

            assertThat(service.findPage(AnimalFilter.ANY, 2, 10)).isSameAs(page);
        }

        @Test
        void ownAnimalsAreOnlyTheLoggedInAssociations() {
            Page<Animal> page = Page.empty();
            when(animalRepository.findByAssociationId(OWNER_ID, PageRequest.of(0, 20, Sort.by("id")))).thenReturn(page);

            assertThat(service.findPageOfAssociation(OWNER_ID, 0, 20)).isSameAs(page);
        }
    }

    private void returnSavedEntity() {
        when(animalRepository.save(any(Animal.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Nested
    class Create {

        private final CreateAnimalRequest request = new CreateAnimalRequest("Buddy", "Friendly", "/images/buddy.jpg",
                AnimalSpecies.DOG, AnimalSize.MEDIUM, AnimalSex.MALE, LocalDate.of(2020, 5, 1));

        @Test
        void savesAnAvailableAnimalForTheLoggedInAssociation() {
            Association association = association(OWNER_ID);
            when(associationRepository.findById(OWNER_ID)).thenReturn(Optional.of(association));
            returnSavedEntity();

            Animal result = service.create(request, OWNER_ID);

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

            assertThatThrownBy(() -> service.create(request, 7L))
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
            Animal animal = ownedAnimal();
            when(animalRepository.findById(ANIMAL_ID)).thenReturn(Optional.of(animal));
            returnSavedEntity();

            Optional<Animal> result = service.update(ANIMAL_ID, request, OWNER_ID);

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

            assertThat(service.update(ANIMAL_ID, request, OWNER_ID)).isEmpty();
            verify(animalRepository, never()).save(any());
        }

        @Test
        void refusesAnotherAssociationsAnimal() {
            Animal animal = ownedAnimal();
            when(animalRepository.findById(ANIMAL_ID)).thenReturn(Optional.of(animal));

            assertThatThrownBy(() -> service.update(ANIMAL_ID, request, OTHER_ASSOCIATION_ID))
                    .isInstanceOf(NotOwnerException.class)
                    .hasMessage("Animal 1 belongs to another association");

            assertThat(animal.getName()).isEqualTo("Buddy");
            verify(animalRepository, never()).save(any());
        }
    }

    @Nested
    class UpdateAdoptionStatus {

        // Rule 4: marking an animal ADOPTED goes through the same logic as approving an application.
        @Test
        void adoptedDelegatesToMarkAnimalAsAdopted() {
            Animal animal = ownedAnimal();
            when(animalRepository.findById(ANIMAL_ID)).thenReturn(Optional.of(animal));

            Optional<Animal> result = service.updateAdoptionStatus(ANIMAL_ID, new UpdateAdoptionStatusRequest(AdoptionStatus.ADOPTED), OWNER_ID);

            assertThat(result).containsSame(animal);
            verify(adoptionApplicationService).markAnimalAsAdopted(animal);
            verify(animalRepository, never()).save(any());
        }

        @Test
        void availableJustChangesTheStatus() {
            Animal animal = ownedAnimal();
            animal.setAdoptionStatus(AdoptionStatus.ADOPTED);
            when(animalRepository.findById(ANIMAL_ID)).thenReturn(Optional.of(animal));

            service.updateAdoptionStatus(ANIMAL_ID, new UpdateAdoptionStatusRequest(AdoptionStatus.AVAILABLE), OWNER_ID);

            assertThat(animal.getAdoptionStatus()).isEqualTo(AdoptionStatus.AVAILABLE);
            verify(animalRepository).save(animal);
            verify(adoptionApplicationService, never()).markAnimalAsAdopted(any());
        }

        @Test
        void returnsEmptyWhenTheAnimalDoesNotExist() {
            when(animalRepository.findById(ANIMAL_ID)).thenReturn(Optional.empty());

            assertThat(service.updateAdoptionStatus(ANIMAL_ID, new UpdateAdoptionStatusRequest(AdoptionStatus.ADOPTED), OWNER_ID)).isEmpty();
            verify(adoptionApplicationService, never()).markAnimalAsAdopted(any());
        }

        @Test
        void refusesAnotherAssociationsAnimal() {
            Animal animal = ownedAnimal();
            when(animalRepository.findById(ANIMAL_ID)).thenReturn(Optional.of(animal));

            assertThatThrownBy(() -> service.updateAdoptionStatus(ANIMAL_ID,
                    new UpdateAdoptionStatusRequest(AdoptionStatus.ADOPTED), OTHER_ASSOCIATION_ID))
                    .isInstanceOf(NotOwnerException.class);

            assertThat(animal.getAdoptionStatus()).isEqualTo(AdoptionStatus.AVAILABLE);
            verify(adoptionApplicationService, never()).markAnimalAsAdopted(any());
            verify(animalRepository, never()).save(any());
        }
    }

    @Nested
    class Delete {

        @Test
        void deletesAnimalWithoutApplications() {
            when(animalRepository.findById(ANIMAL_ID)).thenReturn(Optional.of(ownedAnimal()));
            when(adoptionApplicationService.hasApplications(ANIMAL_ID)).thenReturn(false);

            boolean result = service.delete(ANIMAL_ID, OWNER_ID);

            assertThat(result).isTrue();
            verify(animalRepository).deleteById(ANIMAL_ID);
        }

        @Test
        void throwsBusinessRuleExceptionWhenAnimalHasApplications() {
            when(animalRepository.findById(ANIMAL_ID)).thenReturn(Optional.of(ownedAnimal()));
            when(adoptionApplicationService.hasApplications(ANIMAL_ID)).thenReturn(true);

            assertThatThrownBy(() -> service.delete(ANIMAL_ID, OWNER_ID))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessage("Animal with id 1 has adoption applications and cannot be deleted.");

            verify(animalRepository, never()).deleteById(any());
        }

        @Test
        void refusesAnotherAssociationsAnimalBeforeCheckingItsApplications() {
            when(animalRepository.findById(ANIMAL_ID)).thenReturn(Optional.of(ownedAnimal()));

            assertThatThrownBy(() -> service.delete(ANIMAL_ID, OTHER_ASSOCIATION_ID)).isInstanceOf(NotOwnerException.class);

            verify(adoptionApplicationService, never()).hasApplications(any());
            verify(animalRepository, never()).deleteById(any());
        }

        @Test
        void returnsFalseWhenAnimalDoesNotExist() {
            when(animalRepository.findById(ANIMAL_ID)).thenReturn(Optional.empty());

            boolean result = service.delete(ANIMAL_ID, OWNER_ID);

            assertThat(result).isFalse();
            verify(adoptionApplicationService, never()).hasApplications(any());
            verify(animalRepository, never()).deleteById(any());
        }
    }
}
