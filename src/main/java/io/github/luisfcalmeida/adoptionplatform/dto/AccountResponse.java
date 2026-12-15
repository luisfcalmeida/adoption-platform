package io.github.luisfcalmeida.adoptionplatform.dto;

import io.github.luisfcalmeida.adoptionplatform.entity.Association;

/**
 * The logged-in association. {@code nextStep} says what the frontend should ask for before the account
 * has full access: {@code CHANGE_PASSWORD}, {@code SET_UP_TOTP}, {@code ENTER_TOTP_CODE}, or {@code NONE}.
 */
public record AccountResponse(Long id, String name, String email, boolean mustChangePassword, boolean totpSetUp,
                              NextStep nextStep) {

    public enum NextStep { CHANGE_PASSWORD, SET_UP_TOTP, ENTER_TOTP_CODE, NONE }

    /** {@code totpProvenInSession}: this session already accepted a TOTP code. */
    public static AccountResponse from(Association association, boolean totpProvenInSession) {
        NextStep next;
        if (association.isMustChangePassword()) {
            next = NextStep.CHANGE_PASSWORD;
        } else if (!association.isTotpConfirmed()) {
            next = NextStep.SET_UP_TOTP;
        } else if (!totpProvenInSession) {
            next = NextStep.ENTER_TOTP_CODE;
        } else {
            next = NextStep.NONE;
        }
        return new AccountResponse(association.getId(), association.getName(), association.getEmail(),
                association.isMustChangePassword(), association.isTotpConfirmed(), next);
    }
}
