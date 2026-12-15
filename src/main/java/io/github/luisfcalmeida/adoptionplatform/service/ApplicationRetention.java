package io.github.luisfcalmeida.adoptionplatform.service;

import io.github.luisfcalmeida.adoptionplatform.enums.ApplicationStatus;
import io.github.luisfcalmeida.adoptionplatform.repository.AdoptionApplicationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.Period;
import java.time.ZoneOffset;

/**
 * Applications hold the applicant's personal data, so decided ones (approved or rejected) are deleted
 * {@link #RETENTION} after their decision (docs/security/data-protection.md). Waiting applications stay
 * until the association decides. It runs every day, and also when the app starts: on Render's free plan
 * the app sleeps when idle and might miss the daily run.
 */
@Component
public class ApplicationRetention {

    public static final Period RETENTION = Period.ofMonths(12);

    private static final Logger log = LoggerFactory.getLogger(ApplicationRetention.class);

    private final AdoptionApplicationRepository applicationRepository;
    private final Clock clock;

    public ApplicationRetention(AdoptionApplicationRepository applicationRepository, Clock clock) {
        this.applicationRepository = applicationRepository;
        this.clock = clock;
    }

    @Scheduled(cron = "0 15 3 * * *", zone = "UTC")
    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void deleteExpired() {
        Instant cutoff = cutoff();
        int deleted = applicationRepository.deleteDecidedBefore(cutoff, ApplicationStatus.PENDING);
        // A count and a date only: never who applied.
        log.info("Retention: deleted {} applications decided before {}", deleted, cutoff);
    }

    /** {@link #RETENTION} before now, in calendar months (UTC). */
    Instant cutoff() {
        return clock.instant().atZone(ZoneOffset.UTC).minus(RETENTION).toInstant();
    }
}
