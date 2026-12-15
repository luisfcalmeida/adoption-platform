package io.github.luisfcalmeida.adoptionplatform.security;

import io.github.luisfcalmeida.adoptionplatform.controller.AdoptionApplicationController;
import io.github.luisfcalmeida.adoptionplatform.controller.AnimalController;
import io.github.luisfcalmeida.adoptionplatform.service.AdoptionApplicationService;
import io.github.luisfcalmeida.adoptionplatform.service.AnimalService;
import io.github.luisfcalmeida.adoptionplatform.service.AnimalFilter;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.Page;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static io.github.luisfcalmeida.adoptionplatform.security.TestSecurity.asAssociation;
import static io.github.luisfcalmeida.adoptionplatform.security.TestSecurity.asAssociationThatMustChangePassword;
import static io.github.luisfcalmeida.adoptionplatform.security.TestSecurity.asAssociationWithPasswordOnly;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Who may call what (SecurityConfig), through the real filter chain. */
@WebMvcTest({AnimalController.class, AdoptionApplicationController.class})
@TestSecurity.WithAppSecurity
class SecurityRulesTest {

    private static final String ANIMAL_JSON = """
            {"name": "Buddy", "species": "DOG", "sex": "MALE", "size": "MEDIUM"}
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AnimalService animalService;

    @MockitoBean
    private AdoptionApplicationService adoptionApplicationService;

    @Nested
    class Public {

        @Test
        void anyoneCanBrowseAnimals() throws Exception {
            when(animalService.findPage(any(), anyInt(), anyInt())).thenReturn(Page.empty());

            mockMvc.perform(get("/api/animals")).andExpect(status().isOk());
        }

        @Test
        void submittingAnApplicationNeedsNoLoginButNeedsTheCsrfToken() throws Exception {
            mockMvc.perform(post("/api/animals/1/applications").contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isForbidden());

            mockMvc.perform(post("/api/animals/1/applications").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isBadRequest()); // got past security, failed validation
        }
    }

    @Nested
    class NotLoggedIn {

        @Test
        void writingAnAnimalReturns401() throws Exception {
            mockMvc.perform(post("/api/animals").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(ANIMAL_JSON))
                    // MockMvc doesn't forward sendError to /error, so the ErrorResponse body is checked against the running app
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().string("X-Content-Type-Options", "nosniff"));

            verifyNoInteractions(animalService);
        }

        @Test
        void reviewingAnApplicationReturns401() throws Exception {
            mockMvc.perform(patch("/api/applications/10/approve").with(csrf())).andExpect(status().isUnauthorized());

            verifyNoInteractions(adoptionApplicationService);
        }

        @Test
        void pathsOutsideTheApiAreDeniedByDefault() throws Exception {
            mockMvc.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
        }
    }

    @Nested
    class LoggedIn {

        @Test
        void writeWithoutTheCsrfTokenReturns403() throws Exception {
            mockMvc.perform(delete("/api/animals/1").with(user(TestSecurity.account(false))))
                    .andExpect(status().isForbidden());

            verifyNoInteractions(animalService);
        }

        @Test
        void writeWithTheCsrfTokenIsAllowed() throws Exception {
            when(animalService.delete(1L, 1L)).thenReturn(true);

            mockMvc.perform(delete("/api/animals/1").with(asAssociation())).andExpect(status().isNoContent());
        }

        @Test
        void passwordAloneIsNotEnough() throws Exception {
            mockMvc.perform(post("/api/animals").with(asAssociationWithPasswordOnly())
                            .contentType(MediaType.APPLICATION_JSON).content(ANIMAL_JSON))
                    .andExpect(status().isForbidden());
            mockMvc.perform(patch("/api/applications/1/reject").with(asAssociationWithPasswordOnly()))
                    .andExpect(status().isForbidden());

            verifyNoInteractions(animalService, adoptionApplicationService);
        }

        @Test
        void accountThatMustChangeItsPasswordCanOnlyDoThat() throws Exception {
            mockMvc.perform(delete("/api/animals/1").with(asAssociationThatMustChangePassword()))
                    .andExpect(status().isForbidden());
            mockMvc.perform(patch("/api/applications/10/approve").with(asAssociationThatMustChangePassword()))
                    .andExpect(status().isForbidden());

            verifyNoInteractions(animalService, adoptionApplicationService);
        }

        @Test
        void pathsOutsideTheApiAreStillDenied() throws Exception {
            mockMvc.perform(get("/actuator/env").with(asAssociation())).andExpect(status().isForbidden());
        }
    }
}
