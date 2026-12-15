package io.github.luisfcalmeida.adoptionplatform.dto;

import io.github.luisfcalmeida.adoptionplatform.entity.Association;

/** The logged-in association. {@code mustChangePassword}: the frontend should ask for a new password first. */
public record AccountResponse(Long id, String name, String email, boolean mustChangePassword) {

    public static AccountResponse from(Association association) {
        return new AccountResponse(association.getId(), association.getName(), association.getEmail(),
                association.isMustChangePassword());
    }
}
