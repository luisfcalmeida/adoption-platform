package io.github.luisfcalmeida.adoptionplatform.repository;

import io.github.luisfcalmeida.adoptionplatform.entity.Association;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AssociationRepository extends JpaRepository<Association, Long> {

    /** Emails are stored in lowercase, so pass a lowercase email. */
    Optional<Association> findByEmail(String email);
}
