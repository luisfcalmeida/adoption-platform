package io.github.luisfcalmeida.adoptionplatform.controller;

import io.github.luisfcalmeida.adoptionplatform.dto.CreateApplicationRequest;
import io.github.luisfcalmeida.adoptionplatform.entity.AdoptionApplication;
import io.github.luisfcalmeida.adoptionplatform.entity.Animal;
import io.github.luisfcalmeida.adoptionplatform.enums.ApplicationStatus;
import io.github.luisfcalmeida.adoptionplatform.exception.BusinessRuleException;
import io.github.luisfcalmeida.adoptionplatform.exception.NotOwnerException;
import io.github.luisfcalmeida.adoptionplatform.exception.ResourceNotFoundException;
import io.github.luisfcalmeida.adoptionplatform.service.AdoptionApplicationService;
import io.github.luisfcalmeida.adoptionplatform.security.TestSecurity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static io.github.luisfcalmeida.adoptionplatform.security.TestSecurity.asAssociation;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link AdoptionApplicationController} through the real Spring MVC stack, with the service mocked.
 */
@WebMvcTest(AdoptionApplicationController.class)
@TestSecurity.WithAppSecurity
class AdoptionApplicationControllerTest {

    private static final String APPLICATION_JSON = """
            {"applicantName": "Ana Silva", "applicantEmail": "ana@example.com",
             "applicantPhone": "+351 912 345 678", "message": "I have a big garden."}
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdoptionApplicationService adoptionApplicationService;

    private AdoptionApplication application;

    @BeforeEach
    void setUp() {
        Animal animal = new Animal();
        ReflectionTestUtils.setField(animal, "id", 1L);
        application = new AdoptionApplication(animal, "Ana Silva", "ana@example.com", "+351 912 345 678",
                "I have a big garden.");
        ReflectionTestUtils.setField(application, "id", 10L);
    }

    @Nested
    class Submit {

        @Test
        void returns201WithThePendingApplication() throws Exception {
            when(adoptionApplicationService.submit(any(), eq(1L))).thenReturn(application);

            mockMvc.perform(post("/api/animals/1/applications").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(APPLICATION_JSON))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.id").value(10))
                    .andExpect(jsonPath("$.status").value("PENDING"))
                    .andExpect(jsonPath("$.applicantName").value("Ana Silva"))
                    .andExpect(jsonPath("$.animalId").value(1))
                    .andExpect(jsonPath("$.reviewedAt").isEmpty());

            verify(adoptionApplicationService).submit(new CreateApplicationRequest(
                    "Ana Silva", "ana@example.com", "+351 912 345 678", "I have a big garden."), 1L);
        }

        @Test
        void invalidEmailReturns400AndNeverReachesTheService() throws Exception {
            mockMvc.perform(post("/api/animals/1/applications").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"applicantName\": \"Ana\", \"applicantEmail\": \"not-an-email\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Validation failed"))
                    .andExpect(jsonPath("$.errors.applicantEmail").exists());

            verify(adoptionApplicationService, never()).submit(any(), any());
        }

        @Test
        void unknownAnimalReturns404() throws Exception {
            when(adoptionApplicationService.submit(any(), eq(99L)))
                    .thenThrow(new ResourceNotFoundException("Animal not found with id 99"));

            mockMvc.perform(post("/api/animals/99/applications").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(APPLICATION_JSON))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value("Animal not found with id 99"));
        }

        @Test
        void unavailableAnimalReturns409() throws Exception {
            when(adoptionApplicationService.submit(any(), eq(3L)))
                    .thenThrow(new BusinessRuleException("Animal with id 3 is not available for adoption."));

            mockMvc.perform(post("/api/animals/3/applications").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(APPLICATION_JSON))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value("Animal with id 3 is not available for adoption."));
        }
    }

    @Nested
    class Review {

        @Test
        void approveReturns200WithTheReviewedApplication() throws Exception {
            application.review(ApplicationStatus.APPROVED);
            when(adoptionApplicationService.approve(10L, 1L)).thenReturn(application);

            mockMvc.perform(patch("/api/applications/10/approve").with(asAssociation()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("APPROVED"))
                    .andExpect(jsonPath("$.reviewedAt").isNotEmpty());
        }

        @Test
        void rejectReturns200WithTheReviewedApplication() throws Exception {
            application.review(ApplicationStatus.REJECTED);
            when(adoptionApplicationService.reject(10L, 1L)).thenReturn(application);

            mockMvc.perform(patch("/api/applications/10/reject").with(asAssociation()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("REJECTED"));
        }

        @Test
        void unknownApplicationReturns404() throws Exception {
            when(adoptionApplicationService.approve(99L, 1L))
                    .thenThrow(new ResourceNotFoundException("Application not found with id 99"));

            mockMvc.perform(patch("/api/applications/99/approve").with(asAssociation()))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value("Application not found with id 99"));
        }

        @Test
        void applicationThatIsNotPendingReturns409() throws Exception {
            when(adoptionApplicationService.reject(10L, 1L))
                    .thenThrow(new BusinessRuleException("Application with id 10 is not pending."));

            mockMvc.perform(patch("/api/applications/10/reject").with(asAssociation()))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value("Application with id 10 is not pending."));
        }

        @Test
        void anotherAssociationsApplicationReturns403() throws Exception {
            when(adoptionApplicationService.approve(10L, 1L))
                    .thenThrow(new NotOwnerException("Application 10 is for another association's animal", 1L));

            mockMvc.perform(patch("/api/applications/10/approve").with(asAssociation()))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("Forbidden"));
        }
    }

    @Nested
    class ListForAnimal {

        @Test
        void ownerGetsTheApplicationsWithContactDetails() throws Exception {
            when(adoptionApplicationService.findByAnimal(1L, ApplicationStatus.PENDING, 1L)).thenReturn(List.of(application));

            mockMvc.perform(get("/api/animals/1/applications").param("status", "PENDING").with(asAssociation()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].id").value(10))
                    .andExpect(jsonPath("$[0].applicantEmail").value("ana@example.com"))
                    .andExpect(jsonPath("$[0].applicantPhone").value("+351 912 345 678"));
        }

        @Test
        void anotherAssociationGets403() throws Exception {
            when(adoptionApplicationService.findByAnimal(1L, null, 1L))
                    .thenThrow(new NotOwnerException("Animal 1 belongs to another association", 1L));

            mockMvc.perform(get("/api/animals/1/applications").with(asAssociation()))
                    .andExpect(status().isForbidden());
        }

        @Test
        void anonymousGets401AndTheServiceIsNeverCalled() throws Exception {
            mockMvc.perform(get("/api/animals/1/applications")).andExpect(status().isUnauthorized());

            verify(adoptionApplicationService, never()).findByAnimal(any(), any(), any());
        }

        @Test
        void invalidStatusReturns400() throws Exception {
            mockMvc.perform(get("/api/animals/1/applications").param("status", "MAYBE").with(asAssociation()))
                    .andExpect(status().isBadRequest());
        }
    }
}
