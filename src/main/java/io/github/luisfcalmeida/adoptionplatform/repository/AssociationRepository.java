package io.github.luisfcalmeida.adoptionplatform.repository;

import io.github.luisfcalmeida.adoptionplatform.entity.Association;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

public interface AssociationRepository extends JpaRepository<Association, Long> {

    /** Emails are stored in lowercase, so pass a lowercase email. */
    Optional<Association> findByEmail(String email);

    /**
     * Records that the TOTP code of {@code step} was used, only if no code of that step or a later one was
     * used before. Returns 1 if recorded, 0 if the code was already used: one database statement, so two
     * requests with the same code can't both succeed (ASVS V6.5.1).
     */
    @Modifying
    @Transactional
    @Query("""
            UPDATE Association a SET a.totpLastUsedStep = :step
            WHERE a.id = :id AND (a.totpLastUsedStep IS NULL OR a.totpLastUsedStep < :step)""")
    int recordTotpStep(@Param("id") Long id, @Param("step") long step);
}
