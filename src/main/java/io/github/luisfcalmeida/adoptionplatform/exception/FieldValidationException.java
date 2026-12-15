package io.github.luisfcalmeida.adoptionplatform.exception;

import java.util.Map;

/** A request that passed Bean Validation but fails a check only the server can make (e.g. the password policy). 400. */
public class FieldValidationException extends RuntimeException {

    private final Map<String, String> errors;

    public FieldValidationException(Map<String, String> errors) {
        super("Validation failed");
        this.errors = Map.copyOf(errors);
    }

    public Map<String, String> getErrors() {
        return errors;
    }
}
