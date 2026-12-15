package io.github.luisfcalmeida.adoptionplatform.dto;

/**
 * Shown once. {@code otpauthUri} goes into a QR code for the authenticator app; {@code secret} is for typing
 * it in by hand. Neither is stored in clear on the server.
 */
public record TotpSetupResponse(String secret, String otpauthUri) {
}
