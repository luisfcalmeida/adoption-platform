package io.github.luisfcalmeida.adoptionplatform.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

/** The current password is required too (ASVS V6.2.3). The new one must pass {@code PasswordPolicy}. */
public record ChangePasswordRequest(
        @NotEmpty @Size(max = 128) String currentPassword,
        @NotEmpty @Size(max = 128) String newPassword) {
}
