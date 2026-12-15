package io.github.luisfcalmeida.adoptionplatform.exception;

import io.github.luisfcalmeida.adoptionplatform.dto.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeSet;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidationErrors(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new HashMap<>();

        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            errors.put(fieldError.getField(), fieldError.getDefaultMessage());
        }
        // Field names only: the rejected values may be personal data.
        log.info("Validation failed on fields {}", new TreeSet<>(errors.keySet()));

        return error(HttpStatus.BAD_REQUEST, "Validation failed", errors);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleInvalidJson(HttpMessageNotReadableException ex) {
        // The JSON reader may wrap the size-limit exception; it's still a 413, not a malformed request.
        if (ex.getMostSpecificCause() instanceof RequestBodyTooLargeException tooLarge) {
            return handleRequestBodyTooLarge(tooLarge);
        }
        log.info("Malformed JSON request");
        return error(HttpStatus.BAD_REQUEST, "Malformed JSON request");
    }

    @ExceptionHandler(RequestBodyTooLargeException.class)
    public ResponseEntity<ErrorResponse> handleRequestBodyTooLarge(RequestBodyTooLargeException ex) {
        log.warn("Request body over the size limit rejected");
        return error(HttpStatus.CONTENT_TOO_LARGE, messageFor(HttpStatus.CONTENT_TOO_LARGE));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        Map<String, String> errors = new HashMap<>();

        Class<?> requiredType = ex.getRequiredType();
        if (requiredType != null && requiredType.isEnum()) {
            errors.put(ex.getName(), "must be one of " + Arrays.toString(requiredType.getEnumConstants()));
        } else {
            errors.put(ex.getName(), "invalid value '" + ex.getValue() + "'");
        }
        log.info("Invalid value for request parameter '{}'", ex.getName());

        return error(HttpStatus.BAD_REQUEST, "Invalid request parameter", errors);
    }

    @ExceptionHandler(FieldValidationException.class)
    public ResponseEntity<ErrorResponse> handleFieldValidation(FieldValidationException ex) {
        log.info("Validation failed on fields {}", new TreeSet<>(ex.getErrors().keySet()));
        return error(HttpStatus.BAD_REQUEST, "Validation failed", ex.getErrors());
    }

    /** Login failures. Same message for an unknown email, a wrong password and a disabled account (ASVS V6.3.1). */
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ErrorResponse> handleAuthenticationFailure(AuthenticationException ex) {
        if (ex instanceof CredentialsExpiredException) {
            // Only reached after the password matched, so this reveals nothing to someone guessing.
            return error(HttpStatus.UNAUTHORIZED, "Your initial password has expired. Ask the operator for a new one.");
        }
        return error(HttpStatus.UNAUTHORIZED, "Invalid email or password.");
    }

    /** Another association's animal or application. Logged like Spring Security's other refusals. */
    @ExceptionHandler(NotOwnerException.class)
    public ResponseEntity<ErrorResponse> handleNotOwner(NotOwnerException ex, HttpServletRequest request) {
        log.warn("Access denied (not the owner): {} {} account={}: {}", request.getMethod(), request.getRequestURI(),
                ex.getAssociationId(), ex.getMessage());
        return error(HttpStatus.FORBIDDEN, messageFor(HttpStatus.FORBIDDEN));
    }

    @ExceptionHandler(TooManyRequestsException.class)
    public ResponseEntity<ErrorResponse> handleTooManyRequests(TooManyRequestsException ex) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.RETRY_AFTER, Long.toString(ex.getRetryAfterSeconds()));
        return error(HttpStatus.TOO_MANY_REQUESTS, messageFor(HttpStatus.TOO_MANY_REQUESTS), Map.of(), headers);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ErrorResponse> handleParameterValidation(HandlerMethodValidationException ex) {
        Map<String, String> errors = new HashMap<>();
        ex.getParameterValidationResults().forEach(result -> result.getResolvableErrors().forEach(
                resolvable -> errors.put(result.getMethodParameter().getParameterName(), resolvable.getDefaultMessage())));
        log.info("Invalid value for request parameters {}", new TreeSet<>(errors.keySet()));

        return error(HttpStatus.BAD_REQUEST, "Invalid request parameter", errors);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ErrorResponse> handleMissingParameter(MissingServletRequestParameterException ex) {
        Map<String, String> errors = new HashMap<>();
        errors.put(ex.getParameterName(), "is required");

        return error(HttpStatus.BAD_REQUEST, "Missing request parameter", errors);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleNoResourceFound(NoResourceFoundException ex) {
        return error(HttpStatus.NOT_FOUND, messageFor(HttpStatus.NOT_FOUND));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex) {
        // ex.getHeaders() carries the "Allow" header with the supported methods.
        return error(HttpStatus.METHOD_NOT_ALLOWED, messageFor(HttpStatus.METHOD_NOT_ALLOWED), new HashMap<>(), ex.getHeaders());
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMediaTypeNotSupported(HttpMediaTypeNotSupportedException ex) {
        Map<String, String> errors = new HashMap<>();
        errors.put("Content-Type", "must be application/json");

        // ex.getHeaders() carries the "Accept" header with the supported media types.
        return error(HttpStatus.UNSUPPORTED_MEDIA_TYPE, messageFor(HttpStatus.UNSUPPORTED_MEDIA_TYPE), errors, ex.getHeaders());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDataIntegrityViolation(DataIntegrityViolationException ex) {
        String constraintName = "unknown";
        if (ex.getCause() instanceof ConstraintViolationException constraintViolation
                && constraintViolation.getConstraintName() != null) {
            constraintName = constraintViolation.getConstraintName();
        }
        log.warn("Data integrity violation (constraint: {})", constraintName);

        return error(HttpStatus.CONFLICT, "The request conflicts with existing data.");
    }

    /** Two requests changed the same data at the same time; the second one is rolled back. */
    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<ErrorResponse> handleConcurrentUpdate(OptimisticLockingFailureException ex) {
        log.warn("Concurrent update rejected by optimistic locking");

        return error(HttpStatus.CONFLICT, "The resource was changed by another request. Please try again.");
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleResourceNotFound(ResourceNotFoundException ex) {
        return error(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(BusinessRuleException.class)
    public ResponseEntity<ErrorResponse> handleBusinessRuleException(BusinessRuleException ex) {
        // Business rule messages only contain ids, never personal data.
        log.info("Business rule violation: {}", ex.getMessage());
        return error(HttpStatus.CONFLICT, ex.getMessage());
    }

    /**
     * Safety net for every exception without a handler of its own.
     * Spring's own web exceptions (they implement {@link org.springframework.web.ErrorResponse})
     * keep their status code. Anything else is a bug or an outage: it's logged with its stack trace,
     * and the client only gets a generic 500, never the exception's message.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception ex, HttpServletRequest request) {
        if (ex instanceof org.springframework.web.ErrorResponse springError
                && !springError.getStatusCode().is5xxServerError()) {
            HttpStatusCode status = springError.getStatusCode();
            return error(status, messageFor(status), new HashMap<>(), springError.getHeaders());
        }

        log.error("Unexpected error on {} {}", request.getMethod(), request.getRequestURI(), ex);

        return error(HttpStatus.INTERNAL_SERVER_ERROR, messageFor(HttpStatus.INTERNAL_SERVER_ERROR));
    }

    /**
     * Generic, safe message for a status code, e.g. "Method not allowed".
     * Server errors never describe what went wrong. Shared with {@link ApiErrorController}.
     */
    static String messageFor(HttpStatusCode status) {
        if (status.is5xxServerError()) {
            return "An unexpected error occurred.";
        }
        if (status.value() == HttpStatus.NOT_FOUND.value()) {
            return "Resource not found";
        }
        if (status.value() == HttpStatus.CONTENT_TOO_LARGE.value()) {
            return "Request body too large";
        }
        HttpStatus knownStatus = HttpStatus.resolve(status.value());
        if (knownStatus == null) {
            return "Request could not be processed";
        }
        String reason = knownStatus.getReasonPhrase();
        return reason.charAt(0) + reason.substring(1).toLowerCase();
    }

    static ResponseEntity<ErrorResponse> error(HttpStatusCode status, String message) {
        return error(status, message, new HashMap<>(), HttpHeaders.EMPTY);
    }

    static ResponseEntity<ErrorResponse> error(HttpStatusCode status, String message, Map<String, String> errors) {
        return error(status, message, errors, HttpHeaders.EMPTY);
    }

    /**
     * Builds every error response. The Content-Type is set explicitly, so errors are always sent as JSON,
     * even when the client's Accept header asks for something else. Without it, Spring would try to honour
     * Accept, fail, and replace the real error (e.g. a 404) with an empty 406.
     */
    static ResponseEntity<ErrorResponse> error(HttpStatusCode status, String message, Map<String, String> errors, HttpHeaders headers) {
        return ResponseEntity.status(status)
                .headers(headers)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ErrorResponse(status.value(), message, errors));
    }
}
