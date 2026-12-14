package io.github.luisfcalmeida.adoptionplatform.exception;

import io.github.luisfcalmeida.adoptionplatform.dto.ErrorResponse;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Replaces Spring Boot's default /error endpoint. Errors that never reach a controller
 * (for example, thrown by a servlet filter or rejected by Tomcat) are forwarded here,
 * so they also get the {@link ErrorResponse} format instead of Spring's default body.
 */
@Hidden // Spring's internal error path, not part of the API
@RestController
public class ApiErrorController implements ErrorController {

    @RequestMapping("${server.error.path:/error}")
    public ResponseEntity<ErrorResponse> handleError(HttpServletRequest request) {
        HttpStatus status = HttpStatus.NOT_FOUND;
        if (request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE) instanceof Integer code
                && HttpStatus.resolve(code) != null) {
            status = HttpStatus.resolve(code);
        }
        // A direct request to /error has no status code attribute and is treated as an unknown route.

        return GlobalExceptionHandler.error(status, GlobalExceptionHandler.messageFor(status));
    }
}
