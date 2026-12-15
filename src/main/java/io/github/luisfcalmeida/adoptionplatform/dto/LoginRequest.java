package io.github.luisfcalmeida.adoptionplatform.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

/** The password is never trimmed: it's checked exactly as typed (ASVS V6.2.8). */
public record LoginRequest(
        @NotBlank @Email @Size(max = 254) String email,
        @NotEmpty @Size(max = 128) String password) {
}
