package io.github.luisfcalmeida.adoptionplatform.service;

import io.github.luisfcalmeida.adoptionplatform.entity.Animal;
import io.github.luisfcalmeida.adoptionplatform.exception.BusinessRuleException;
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
