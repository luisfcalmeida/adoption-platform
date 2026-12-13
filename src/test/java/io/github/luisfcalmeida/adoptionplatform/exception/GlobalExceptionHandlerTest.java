package io.github.luisfcalmeida.adoptionplatform.exception;

import io.github.luisfcalmeida.adoptionplatform.dto.ErrorResponse;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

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
}
