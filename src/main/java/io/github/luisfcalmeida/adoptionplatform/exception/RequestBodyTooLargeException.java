package io.github.luisfcalmeida.adoptionplatform.exception;

/** Thrown while reading a request body that turns out to be larger than allowed (413). */
public class RequestBodyTooLargeException extends RuntimeException {

    public RequestBodyTooLargeException(long maxBytes) {
        super("Request body exceeds " + maxBytes + " bytes");
    }
}
