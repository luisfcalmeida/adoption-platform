package io.github.luisfcalmeida.adoptionplatform.service;

import io.github.luisfcalmeida.adoptionplatform.enums.ApplicationStatus;
import io.github.luisfcalmeida.adoptionplatform.repository.AdoptionApplicationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ApplicationRetentionTest {

    private final AdoptionApplicationRepository repository = mock(AdoptionApplicationRepository.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-15T03:15:00Z"), ZoneOffset.UTC);
    private final ApplicationRetention retention = new ApplicationRetention(repository, clock);

    @Test
    void deletesDecidedApplicationsOlderThanTwelveMonths() {
        when(repository.deleteDecidedBefore(Instant.parse("2025-12-15T03:15:00Z"), ApplicationStatus.PENDING)).thenReturn(3);

        retention.deleteExpired();

        // Waiting applications are excluded in the query itself (status <> PENDING).
        verify(repository).deleteDecidedBefore(Instant.parse("2025-12-15T03:15:00Z"), ApplicationStatus.PENDING);
    }

    @Test
    void countsCalendarMonths() {
        ApplicationRetention onLeapDay = new ApplicationRetention(repository,
                Clock.fixed(Instant.parse("2028-02-29T10:00:00Z"), ZoneOffset.UTC));

        assertThat(onLeapDay.cutoff()).isEqualTo(Instant.parse("2027-02-28T10:00:00Z"));
    }

    @Test
    void runsDailyAndWhenTheAppStarts() throws NoSuchMethodException {
        var method = ApplicationRetention.class.getMethod("deleteExpired");

        assertThat(method.getAnnotation(Scheduled.class).cron()).isEqualTo("0 15 3 * * *");
        assertThat(method.getAnnotation(EventListener.class).value()).containsExactly(ApplicationReadyEvent.class);
    }
}
