package io.github.luisfcalmeida.adoptionplatform.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

/** The account's password again, before ending sessions (ASVS V7.5.2). */
public record ReauthenticationRequest(@NotEmpty @Size(max = 128) String password) {
}
