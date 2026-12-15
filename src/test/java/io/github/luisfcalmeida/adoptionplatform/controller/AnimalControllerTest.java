package io.github.luisfcalmeida.adoptionplatform.controller;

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
import io.github.luisfcalmeida.adoptionplatform.exception.NotOwnerException;
import io.github.luisfcalmeida.adoptionplatform.service.AnimalService;
import io.github.luisfcalmeida.adoptionplatform.service.AnimalFilter;
import io.github.luisfcalmeida.adoptionplatform.security.TestSecurity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static io.github.luisfcalmeida.adoptionplatform.security.TestSecurity.asAssociation;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The happy paths of {@link AnimalController} through the real Spring MVC stack: status codes, JSON shape and
 * what reaches the service. The error formats are covered by {@code ErrorResponseWebMvcTest}.
 */
@WebMvcTest(AnimalController.class)
@TestSecurity.WithAppSecurity
class AnimalControllerTest {

    private static final String ANIMAL_JSON = """
            {"name": "Buddy", "description": "Friendly", "photoUrl": "/images/buddy.jpg", "species": "DOG",
             "size": "MEDIUM", "sex": "MALE", "birthDate": "2020-05-01"}
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AnimalService animalService;

    private Animal buddy;

    @BeforeEach
    void setUp() {
        Association association = new Association("Happy Paws", "contact@happypaws.example", "212345678", "Lisbon", null);
        ReflectionTestUtils.setField(association, "id", 7L);
        buddy = new Animal("Buddy", "Friendly", "/images/buddy.jpg", AnimalSpecies.DOG, AnimalSize.MEDIUM,
                AnimalSex.MALE, LocalDate.of(2020, 5, 1), association);
        ReflectionTestUtils.setField(buddy, "id", 1L);
    }

    @Nested
    class Read {

        @Test
        void listReturnsThePageContent() throws Exception {
            when(animalService.findPage(AnimalFilter.ANY, 0, 20)).thenReturn(new PageImpl<>(List.of(buddy), PageRequest.of(0, 20), 1));

            mockMvc.perform(get("/api/animals"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].id").value(1))
                    .andExpect(jsonPath("$.content[0].name").value("Buddy"))
                    .andExpect(jsonPath("$.totalElements").value(1));
        }

        @Test
        void listPassesTheFiltersToTheService() throws Exception {
            AnimalFilter filter = new AnimalFilter(AnimalSpecies.DOG, AnimalSize.MEDIUM, AdoptionStatus.AVAILABLE);
            when(animalService.findPage(filter, 0, 12)).thenReturn(new PageImpl<>(List.of(buddy), PageRequest.of(0, 12), 1));

            mockMvc.perform(get("/api/animals").param("size", "12").param("species", "DOG")
                            .param("animalSize", "MEDIUM").param("adoptionStatus", "AVAILABLE"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].name").value("Buddy"));
        }

        @Test
        void listRejectsAnUnknownFilterValue() throws Exception {
            mockMvc.perform(get("/api/animals").param("species", "DRAGON")).andExpect(status().isBadRequest());
            mockMvc.perform(get("/api/animals").param("animalSize", "dog' OR 1=1")).andExpect(status().isBadRequest());
            mockMvc.perform(get("/api/animals").param("adoptionStatus", "available")).andExpect(status().isBadRequest());
            verifyNoInteractions(animalService);
        }

        @Test
        void getByIdReturnsTheAnimalWithOnlyTheAssociationSummary() throws Exception {
            when(animalService.findById(1L)).thenReturn(Optional.of(buddy));

            mockMvc.perform(get("/api/animals/1"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.name").value("Buddy"))
                    .andExpect(jsonPath("$.species").value("DOG"))
                    .andExpect(jsonPath("$.birthDate").value("2020-05-01"))
                    .andExpect(jsonPath("$.adoptionStatus").value("AVAILABLE"))
                    .andExpect(jsonPath("$.association.id").value(7))
                    .andExpect(jsonPath("$.association.name").value("Happy Paws"))
                    // The association's contact data and the timestamps are not exposed.
                    .andExpect(jsonPath("$.association.email").doesNotExist())
                    .andExpect(jsonPath("$.createdAt").doesNotExist());
        }
    }

    @Nested
    class Write {

        @Test
        void createReturns201WithTheNewAnimal() throws Exception {
            when(animalService.create(any(), eq(1L))).thenReturn(buddy);

            mockMvc.perform(post("/api/animals").with(asAssociation()).contentType(MediaType.APPLICATION_JSON).content(ANIMAL_JSON))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.id").value(1))
                    .andExpect(jsonPath("$.name").value("Buddy"));

            verify(animalService).create(eq(new CreateAnimalRequest("Buddy", "Friendly", "/images/buddy.jpg",
                    AnimalSpecies.DOG, AnimalSize.MEDIUM, AnimalSex.MALE, LocalDate.of(2020, 5, 1))), eq(1L));
        }

        @Test
        void createIgnoresAnAssociationIdInTheBody() throws Exception {
            when(animalService.create(any(), eq(1L))).thenReturn(buddy);
            String withOtherAssociation = ANIMAL_JSON.replace("}", ", \"associationId\": 99}");

            mockMvc.perform(post("/api/animals").with(asAssociation()).contentType(MediaType.APPLICATION_JSON).content(withOtherAssociation))
                    .andExpect(status().isCreated());

            verify(animalService).create(any(), eq(1L));
        }

        @Test
        void anotherAssociationsAnimalReturns403() throws Exception {
            when(animalService.delete(5L, 1L)).thenThrow(new NotOwnerException("Animal 5 belongs to another association", 1L));

            mockMvc.perform(delete("/api/animals/5").with(asAssociation()))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.status").value(403))
                    .andExpect(jsonPath("$.message").value("Forbidden"));
        }

        @Test
        void updateReturns200WithTheUpdatedAnimal() throws Exception {
            when(animalService.update(eq(1L), any(), eq(1L))).thenReturn(Optional.of(buddy));

            mockMvc.perform(put("/api/animals/1").with(asAssociation()).contentType(MediaType.APPLICATION_JSON).content(ANIMAL_JSON))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.name").value("Buddy"));

            verify(animalService).update(1L, new UpdateAnimalRequest("Buddy", "Friendly", "/images/buddy.jpg",
                    AnimalSpecies.DOG, AnimalSize.MEDIUM, AnimalSex.MALE, LocalDate.of(2020, 5, 1)), 1L);
        }

        @Test
        void statusChangeReturns200WithTheNewStatus() throws Exception {
            buddy.setAdoptionStatus(AdoptionStatus.ADOPTED);
            when(animalService.updateAdoptionStatus(eq(1L), any(), eq(1L))).thenReturn(Optional.of(buddy));

            mockMvc.perform(patch("/api/animals/1/status").with(asAssociation()).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"adoptionStatus\": \"ADOPTED\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.adoptionStatus").value("ADOPTED"));

            verify(animalService).updateAdoptionStatus(1L, new UpdateAdoptionStatusRequest(AdoptionStatus.ADOPTED), 1L);
        }

        @Test
        void deleteReturns204WithoutBody() throws Exception {
            when(animalService.delete(1L, 1L)).thenReturn(true);

            mockMvc.perform(delete("/api/animals/1").with(asAssociation()))
                    .andExpect(status().isNoContent())
                    .andExpect(content().string(""));
        }

        @Test
        void deletingAnAnimalWithApplicationsReturns409() throws Exception {
            when(animalService.delete(1L, 1L)).thenThrow(
                    new BusinessRuleException("Animal with id 1 has adoption applications and cannot be deleted."));

            mockMvc.perform(delete("/api/animals/1").with(asAssociation()))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value("Animal with id 1 has adoption applications and cannot be deleted."));
        }
    }
}
