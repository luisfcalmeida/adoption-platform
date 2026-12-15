package io.github.luisfcalmeida.adoptionplatform.security;

import io.github.luisfcalmeida.adoptionplatform.config.ClientIpResolver;
import io.github.luisfcalmeida.adoptionplatform.entity.Association;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.FactorGrantedAuthority;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

/** Helpers for {@code @WebMvcTest}s that go through the real security rules. */
public final class TestSecurity {

    /** The beans a {@code @WebMvcTest} needs for the app's security rules and filters (it only loads web beans). */
    @Target(ElementType.TYPE)
    @Retention(RetentionPolicy.RUNTIME)
    @Import({SecurityConfig.class, ClientIpResolver.class, LoginSessions.class})
    public @interface WithAppSecurity {
    }

    private TestSecurity() {
    }

    /** Logged in as association 1 (password already changed, password and TOTP code accepted), with a CSRF token. */
    public static RequestPostProcessor asAssociation() {
        return loggedIn(account(false), AssociationAccount.FACTOR_PASSWORD, AssociationAccount.FACTOR_TOTP);
    }

    /** Password accepted, TOTP code not entered yet (or TOTP not set up yet), with a valid CSRF token. */
    public static RequestPostProcessor asAssociationWithPasswordOnly() {
        return loggedIn(account(false), AssociationAccount.FACTOR_PASSWORD);
    }

    /** Logged in with an initial password that still has to be changed, with a valid CSRF token. */
    public static RequestPostProcessor asAssociationThatMustChangePassword() {
        return loggedIn(account(true), AssociationAccount.FACTOR_PASSWORD);
    }

    private static RequestPostProcessor loggedIn(AssociationAccount account, String... factors) {
        List<GrantedAuthority> authorities = new ArrayList<>(account.getAuthorities());
        for (String factor : factors) {
            authorities.add(FactorGrantedAuthority.fromAuthority(factor));
        }
        Authentication token = UsernamePasswordAuthenticationToken.authenticated(account, null, authorities);
        return request -> csrf().postProcessRequest(authentication(token).postProcessRequest(request));
    }

    public static AssociationAccount account(boolean mustChangePassword) {
        Association association = new Association("Happy Paws", "contact@happypaws.example", "212345678", "Lisbon", null);
        ReflectionTestUtils.setField(association, "id", 1L);
        association.setInitialPassword("{bcrypt}hash", Instant.parse("2100-01-01T00:00:00Z"));
        if (!mustChangePassword) {
            association.changePassword("{bcrypt}hash");
        }
        AssociationAccount account = AssociationAccount.from(association, Instant.parse("2026-01-01T00:00:00Z"));
        account.eraseCredentials();
        return account;
    }
}
