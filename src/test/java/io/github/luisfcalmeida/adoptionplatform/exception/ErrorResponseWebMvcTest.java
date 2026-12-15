package io.github.luisfcalmeida.adoptionplatform.exception;

import io.github.luisfcalmeida.adoptionplatform.controller.AnimalController;
import io.github.luisfcalmeida.adoptionplatform.service.AnimalService;
import io.github.luisfcalmeida.adoptionplatform.service.AnimalFilter;
import io.github.luisfcalmeida.adoptionplatform.security.TestSecurity;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import java.util.List;

import static io.github.luisfcalmeida.adoptionplatform.security.TestSecurity.asAssociation;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Checks, through the real Spring MVC stack, that every kind of error comes back in the
 * {@code ErrorResponse} format. Only the web layer is started: the service is a mock and
 * no database is needed.
 */
@WebMvcTest(AnimalController.class)
@TestSecurity.WithAppSecurity
@ExtendWith(OutputCaptureExtension.class)
class ErrorResponseWebMvcTest {

    private static final String VALID_ANIMAL_JSON = """
            {"name": "Buddy", "species": "DOG", "sex": "MALE"}
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AnimalService animalService;

    @Nested
    class AnimalNotFound {

        @Test
        void getReturns404WithErrorResponse() throws Exception {
            when(animalService.findById(99L)).thenReturn(Optional.empty());

            mockMvc.perform(get("/api/animals/99"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.status").value(404))
                    .andExpect(jsonPath("$.message").value("Animal not found with id 99"))
                    .andExpect(jsonPath("$.errors").isEmpty());
        }

        @Test
        void putReturns404WithErrorResponse() throws Exception {
            when(animalService.update(anyLong(), any(), anyLong())).thenReturn(Optional.empty());

            mockMvc.perform(put("/api/animals/99").with(asAssociation()).contentType(MediaType.APPLICATION_JSON).content(VALID_ANIMAL_JSON))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value("Animal not found with id 99"));
        }

        @Test
        void patchStatusReturns404WithErrorResponse() throws Exception {
            when(animalService.updateAdoptionStatus(anyLong(), any(), anyLong())).thenReturn(Optional.empty());

            mockMvc.perform(patch("/api/animals/99/status").with(asAssociation())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"adoptionStatus\": \"AVAILABLE\"}"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value("Animal not found with id 99"));
        }

        @Test
        void deleteReturns404WithErrorResponse() throws Exception {
            when(animalService.delete(99L, 1L)).thenReturn(false);

            mockMvc.perform(delete("/api/animals/99").with(asAssociation()))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value("Animal not found with id 99"));
        }
    }

    @Nested
    class RequestErrors {

        @Test
        void errorResponsesAlsoCarryTheSecurityHeaders() throws Exception {
            mockMvc.perform(get("/api/does-not-exist").with(asAssociation()))
                    .andExpect(status().isNotFound())
                    .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                    .andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(header().exists("Content-Security-Policy"))
                    .andExpect(header().exists("Strict-Transport-Security"));
        }

        @Test
        void rejectedOversizedBodyAlsoCarriesTheSecurityHeaders() throws Exception {
            mockMvc.perform(post("/api/animals").with(asAssociation()).contentType(MediaType.APPLICATION_JSON).content("a".repeat(70 * 1024)))
                    .andExpect(status().isContentTooLarge())
                    .andExpect(header().string("X-Content-Type-Options", "nosniff"));
        }

        @Test
        void unknownRouteReturns404WithErrorResponse() throws Exception {
            mockMvc.perform(get("/api/does-not-exist").with(asAssociation()))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.status").value(404))
                    .andExpect(jsonPath("$.message").value("Resource not found"));
        }

        @Test
        void unsupportedMethodReturns405WithAllowHeader() throws Exception {
            mockMvc.perform(post("/api/animals/1").with(asAssociation()).contentType(MediaType.APPLICATION_JSON).content(VALID_ANIMAL_JSON))
                    .andExpect(status().isMethodNotAllowed())
                    .andExpect(header().string("Allow", containsString("GET")))
                    .andExpect(jsonPath("$.status").value(405))
                    .andExpect(jsonPath("$.message").value("Method not allowed"));
        }

        @Test
        void nonJsonBodyReturns415() throws Exception {
            mockMvc.perform(post("/api/animals").with(asAssociation()).contentType(MediaType.TEXT_PLAIN).content("Buddy"))
                    .andExpect(status().isUnsupportedMediaType())
                    .andExpect(jsonPath("$.status").value(415))
                    .andExpect(jsonPath("$.message").value("Unsupported media type"))
                    .andExpect(jsonPath("$.errors['Content-Type']").value("must be application/json"));
        }

        @Test
        void invalidPhotoUrlReturns400WithFieldMessage() throws Exception {
            mockMvc.perform(post("/api/animals").with(asAssociation()).contentType(MediaType.APPLICATION_JSON).content("""
                            {"name": "Buddy", "species": "DOG", "sex": "MALE",
                             "photoUrl": "javascript:alert(1)"}
                            """))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Validation failed"))
                    .andExpect(jsonPath("$.errors.photoUrl").value("must be an https URL or a path like /images/name.jpg"));
        }

        @Test
        void validationMessagesAreInEnglishWhateverTheClientLanguage() throws Exception {
            String longDescription = "a".repeat(2001);

            mockMvc.perform(post("/api/animals").with(asAssociation()).contentType(MediaType.APPLICATION_JSON)
                            .header("Accept-Language", "pt-PT")
                            .content("{\"name\": \"Buddy\", \"species\": \"DOG\", \"sex\": \"MALE\", "
                                    + "\"description\": \"" + longDescription + "\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.description").value("size must be between 0 and 2000"));
        }

        @Test
        void validationFailureIsLoggedWithFieldNamesButNotTheRejectedValues(CapturedOutput output) throws Exception {
            mockMvc.perform(post("/api/animals").with(asAssociation()).contentType(MediaType.APPLICATION_JSON).content("""
                            {"name": "Buddy", "species": "DOG", "sex": "MALE",
                             "photoUrl": "javascript:alert('secret-value')"}
                            """))
                    .andExpect(status().isBadRequest())
                    .andExpect(header().exists("X-Request-Id"));

            assertThat(output).contains("Validation failed on fields [photoUrl]").doesNotContain("secret-value");
        }

        @Test
        void bodyOverTheSizeLimitIsRejectedWith413() throws Exception {
            String hugeDescription = "a".repeat(70 * 1024);

            mockMvc.perform(post("/api/animals").with(asAssociation()).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\": \"Buddy\", \"description\": \"" + hugeDescription + "\"}"))
                    .andExpect(status().isContentTooLarge());
        }

        @Test
        void malformedJsonReturns400() throws Exception {
            mockMvc.perform(post("/api/animals").with(asAssociation()).contentType(MediaType.APPLICATION_JSON).content("{"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Malformed JSON request"));
        }

        @Test
        void errorIsJsonEvenWhenClientAcceptsOnlyHtml() throws Exception {
            when(animalService.findById(99L)).thenReturn(Optional.empty());

            mockMvc.perform(get("/api/animals/99").accept(MediaType.TEXT_HTML))
                    .andExpect(status().isNotFound())
                    .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                    .andExpect(jsonPath("$.message").value("Animal not found with id 99"));
        }

        @Test
        void invalidIdReturns400() throws Exception {
            mockMvc.perform(get("/api/animals/abc"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Invalid request parameter"))
                    .andExpect(jsonPath("$.errors.id").value("invalid value 'abc'"));
        }
    }

    @Nested
    class Pagination {

        @Test
        void listReturnsAPageWithItsMetadata() throws Exception {
            when(animalService.findPage(AnimalFilter.ANY, 1, 2)).thenReturn(new PageImpl<>(List.of(), PageRequest.of(1, 2), 5));

            mockMvc.perform(get("/api/animals").param("page", "1").param("size", "2"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content").isArray())
                    .andExpect(jsonPath("$.page").value(1))
                    .andExpect(jsonPath("$.size").value(2))
                    .andExpect(jsonPath("$.totalElements").value(5))
                    .andExpect(jsonPath("$.totalPages").value(3));
        }

        @Test
        void defaultsToTheFirstPageOf20() throws Exception {
            when(animalService.findPage(AnimalFilter.ANY, 0, 20)).thenReturn(Page.empty(PageRequest.of(0, 20)));

            mockMvc.perform(get("/api/animals")).andExpect(status().isOk());

            verify(animalService).findPage(AnimalFilter.ANY, 0, 20);
        }

        @Test
        void sizeAboveTheMaximumReturns400() throws Exception {
            mockMvc.perform(get("/api/animals").param("size", "101"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Invalid request parameter"))
                    .andExpect(jsonPath("$.errors.size").value("must be less than or equal to 100"));
        }

        @Test
        void negativePageReturns400() throws Exception {
            mockMvc.perform(get("/api/animals").param("page", "-1"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.page").value("must be greater than or equal to 0"));
        }

        @Test
        void nonNumericSizeReturns400() throws Exception {
            mockMvc.perform(get("/api/animals").param("size", "lots"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.size").value("invalid value 'lots'"));
        }
    }

    @Nested
    class UnexpectedErrors {

        @Test
        void unexpectedExceptionReturnsGeneric500WithoutDetails() throws Exception {
            when(animalService.findPage(any(), anyInt(), anyInt())).thenThrow(new IllegalStateException("connection to db-host:5432 refused"));

            mockMvc.perform(get("/api/animals"))
                    .andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.status").value(500))
                    .andExpect(jsonPath("$.message").value("An unexpected error occurred."))
                    .andExpect(jsonPath("$.errors").isEmpty())
                    .andExpect(content().string(not(containsString("db-host"))));
        }
    }
}
