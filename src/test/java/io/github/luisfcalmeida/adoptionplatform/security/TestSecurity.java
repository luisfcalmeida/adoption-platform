package io.github.luisfcalmeida.adoptionplatform.security;

import io.github.luisfcalmeida.adoptionplatform.config.ClientIpResolver;
import io.github.luisfcalmeida.adoptionplatform.entity.Association;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.time.Instant;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

/** Helpers for {@code @WebMvcTest}s that go through the real security rules. */
public final class TestSecurity {

    /** The beans a {@code @WebMvcTest} needs for the app's security rules and filters (it only loads web beans). */
    @Target(ElementType.TYPE)
    @Retention(RetentionPolicy.RUNTIME)
    @Import({SecurityConfig.class, ClientIpResolver.class})
    public @interface WithAppSecurity {
    }

    private TestSecurity() {
    }

    /** Logged in as association 1 (password already changed), with a valid CSRF token. */
    public static RequestPostProcessor asAssociation() {
        return request -> csrf().postProcessRequest(authentication(token(account(false))).postProcessRequest(request));
    }

    /** Logged in with an initial password that still has to be changed, with a valid CSRF token. */
    public static RequestPostProcessor asAssociationThatMustChangePassword() {
        return request -> csrf().postProcessRequest(authentication(token(account(true))).postProcessRequest(request));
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

    private static UsernamePasswordAuthenticationToken token(AssociationAccount account) {
        return UsernamePasswordAuthenticationToken.authenticated(account, null, account.getAuthorities());
    }
}
