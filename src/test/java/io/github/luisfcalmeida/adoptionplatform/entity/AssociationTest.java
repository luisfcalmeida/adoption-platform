package io.github.luisfcalmeida.adoptionplatform.entity;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class AssociationTest {

    private final Instant now = Instant.parse("2026-12-15T10:00:00Z");

    @Test
    void storesEmailsInLowercase() {
        Association association = new Association("Happy Paws", "Info@HappyPaws.Example", null, null, null);
        assertThat(association.getEmail()).isEqualTo("info@happypaws.example");

        association.setEmail("NEW@Example.org");
        assertThat(association.getEmail()).isEqualTo("new@example.org");
    }

    @Test
    void applicantEmailsAreStoredInLowercaseToo() {
        AdoptionApplication application = new AdoptionApplication(new Animal(), "Ana", "Ana.Silva@Example.COM", null, null);

        assertThat(application.getApplicantEmail()).isEqualTo("ana.silva@example.com");
    }

    @Test
    void newAccountHasNoPasswordAndMustChooseOne() {
        Association association = new Association();

        assertThat(association.getPasswordHash()).isNull();
        assertThat(association.isEnabled()).isTrue();
        assertThat(association.isMustChangePassword()).isTrue();
    }

    @Test
    void initialPasswordExpiresAndMustBeChanged() {
        Association association = new Association();
        association.setInitialPassword("{bcrypt}hash", now.plus(Duration.ofHours(24)));

        assertThat(association.isMustChangePassword()).isTrue();
        assertThat(association.isPasswordExpired(now)).isFalse();
        assertThat(association.isPasswordExpired(now.plus(Duration.ofHours(24)))).isTrue();
    }

    @Test
    void chosenPasswordNeverExpires() {
        Association association = new Association();
        association.setInitialPassword("{bcrypt}initial", now.plus(Duration.ofHours(24)));

        association.changePassword("{bcrypt}chosen");

        assertThat(association.getPasswordHash()).isEqualTo("{bcrypt}chosen");
        assertThat(association.isMustChangePassword()).isFalse();
        assertThat(association.getPasswordExpiresAt()).isNull();
        assertThat(association.isPasswordExpired(now.plus(Duration.ofDays(3650)))).isFalse();
    }
}
