package io.github.luisfcalmeida.adoptionplatform.dto;

/**
 * Validation rules shared by several request DTOs. They are compile-time constants,
 * so they can be used inside annotations such as {@code @Pattern(regexp = ...)}.
 */
public final class ValidationRules {

    public static final int MAX_FREE_TEXT_LENGTH = 2000;
    public static final int MAX_PHOTO_URL_LENGTH = 500;

    /**
     * Either an absolute https URL (no spaces, quotes or angle brackets), or a photo bundled with the app,
     * like "/images/buddy.jpg". The file name can't contain "/" or start with ".", so "../" is impossible.
     * Anything else is rejected, including "javascript:", "data:", "http:" and "//host/...".
     */
    public static final String PHOTO_URL_PATTERN =
            "^(https://[^\\s/?#\"'<>\\\\]+[^\\s\"'<>\\\\]*|/images/[A-Za-z0-9_-]+\\.(jpg|jpeg|png|webp))$";
    public static final String PHOTO_URL_MESSAGE = "must be an https URL or a path like /images/name.jpg";

    /** Optional "+", then digits, optionally separated by single spaces: "+351 912 345 678". At least 6 digits. */
    public static final String PHONE_PATTERN = "^\\+?[0-9]( ?[0-9]){5,}$";
    public static final String PHONE_MESSAGE = "must contain only digits and single spaces, optionally starting with +";

    private ValidationRules() {
    }
}
