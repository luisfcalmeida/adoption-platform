package io.github.luisfcalmeida.adoptionplatform.entity;

import java.util.Locale;

/** Emails are stored in lowercase (migration V7 enforces it with a CHECK constraint). */
final class EmailAddresses {

    private EmailAddresses() {
    }

    static String normalize(String email) {
        return email == null ? null : email.toLowerCase(Locale.ROOT);
    }
}
