package io.github.luisfcalmeida.adoptionplatform.exception;

import io.github.luisfcalmeida.adoptionplatform.dto.ErrorResponse;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.server.ResponseStatusException;

import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void dataIntegrityViolationReturnsGenericConflictWithoutDatabaseDetails() {
        SQLException sqlException = new SQLException(
                "update or delete on table \"animal\" violates foreign key constraint \"fk_application_animal\"");
        DataIntegrityViolationException exception = new DataIntegrityViolationException(
                "could not execute statement",
                new ConstraintViolationException("could not execute statement", sqlException, "fk_application_animal"));

        ResponseEntity<ErrorResponse> response = handler.handleDataIntegrityViolation(exception);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(409);
        assertThat(response.getBody().message()).isEqualTo("The request conflicts with existing data.");
        assertThat(response.getBody().message()).doesNotContain("fk_application_animal", "animal");
        assertThat(response.getBody().errors()).isEmpty();
    }

    @Test
    void dataIntegrityViolationWithoutConstraintDetailsStillReturnsConflict() {
        ResponseEntity<ErrorResponse> response =
                handler.handleDataIntegrityViolation(new DataIntegrityViolationException("unknown"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void missingParameterReturns400NamingTheParameter() {
        ResponseEntity<ErrorResponse> response =
                handler.handleMissingParameter(new MissingServletRequestParameterException("status", "ApplicationStatus"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().message()).isEqualTo("Missing request parameter");
        assertThat(response.getBody().errors()).containsEntry("status", "is required");
    }

    @Test
    void springWebExceptionKeepsItsStatusInCatchAll() {
        ResponseEntity<ErrorResponse> response =
                handler.handleUnexpected(new ResponseStatusException(HttpStatus.CONFLICT, "internal detail"), new MockHttpServletRequest());

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().message()).isEqualTo("Conflict").doesNotContain("internal detail");
    }

    @Test
    void unexpectedExceptionReturnsGeneric500() {
        ResponseEntity<ErrorResponse> response =
                handler.handleUnexpected(new NullPointerException("animal.name"), new MockHttpServletRequest("GET", "/api/animals"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().message()).isEqualTo("An unexpected error occurred.");
        assertThat(response.getBody().errors()).isEmpty();
    }

    @Test
    void requestBodyTooLargeReturns413() {
        ResponseEntity<ErrorResponse> response = handler.handleRequestBodyTooLarge(new RequestBodyTooLargeException(65536));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONTENT_TOO_LARGE);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().message()).isEqualTo("Request body too large");
    }

    @Test
    void concurrentUpdateReturns409AskingToRetry() {
        ResponseEntity<ErrorResponse> response = handler.handleConcurrentUpdate(
                new ObjectOptimisticLockingFailureException("io.github.luisfcalmeida.adoptionplatform.entity.Animal", 1L));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().message())
                .isEqualTo("The resource was changed by another request. Please try again.")
                .doesNotContain("entity", "Animal");
    }
}
