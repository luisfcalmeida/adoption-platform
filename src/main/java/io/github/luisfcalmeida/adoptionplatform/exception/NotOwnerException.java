package io.github.luisfcalmeida.adoptionplatform.exception;

/**
 * The logged-in association asked for an animal or application of another association. 403.
 * The message is for the log only; the client gets a generic "Forbidden".
 */
public class NotOwnerException extends RuntimeException {

    private final Long associationId;

    public NotOwnerException(String message, Long associationId) {
        super(message);
        this.associationId = associationId;
    }

    public Long getAssociationId() {
        return associationId;
    }
}
