package io.github.luisfcalmeida.adoptionplatform.security;

import io.github.luisfcalmeida.adoptionplatform.repository.AssociationRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.Locale;

/** Loads an association by email for login. An account without a password can't log in, as if it didn't exist. */
@Service
public class AssociationAccountService implements UserDetailsService {

    private final AssociationRepository associationRepository;
    private final Clock clock;

    public AssociationAccountService(AssociationRepository associationRepository, Clock clock) {
        this.associationRepository = associationRepository;
        this.clock = clock;
    }

    @Override
    public UserDetails loadUserByUsername(String email) {
        return associationRepository.findByEmail(email.toLowerCase(Locale.ROOT))
                .filter(association -> association.getPasswordHash() != null)
                .map(association -> AssociationAccount.from(association, clock.instant()))
                // Spring Security turns this into the same "bad credentials" error as a wrong password,
                // and still hashes the given password so the response takes as long.
                .orElseThrow(() -> new UsernameNotFoundException("No account for this email"));
    }
}
