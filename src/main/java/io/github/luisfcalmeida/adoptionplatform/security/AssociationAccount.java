package io.github.luisfcalmeida.adoptionplatform.security;

import io.github.luisfcalmeida.adoptionplatform.entity.Association;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.FactorGrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.io.Serial;
import java.time.Instant;
import java.util.Collection;
import java.util.List;

/**
 * A logged-in association, as Spring Security sees it. Stored in the session (serialized into Postgres by
 * Spring Session), so it holds only what's needed: the password hash is erased right after login.
 * <p>
 * Authorities:
 * <ul>
 *   <li>{@link #ROLE_ASSOCIATION}: may manage animals and applications.</li>
 *   <li>{@link #PASSWORD_CHANGE_REQUIRED}: logged in with an operator-set initial password; may only see who
 *       it is, change the password and log out.</li>
 * </ul>
 * Factors proven in this session are authorities too: {@link #FACTOR_PASSWORD} (added by Spring Security at
 * login) and {@link #FACTOR_TOTP} (added by {@code TotpController}). Full access needs both (SecurityConfig).
 */
public final class AssociationAccount implements UserDetails, CredentialsContainer {

    @Serial
    private static final long serialVersionUID = 1L;

    public static final String ROLE_ASSOCIATION = "ROLE_ASSOCIATION";
    public static final String PASSWORD_CHANGE_REQUIRED = "PASSWORD_CHANGE_REQUIRED";
    public static final String FACTOR_PREFIX = "FACTOR_";
    public static final String FACTOR_PASSWORD = FactorGrantedAuthority.PASSWORD_AUTHORITY;
    public static final String FACTOR_TOTP = "FACTOR_TOTP";

    private final Long id;
    private final String email;
    private final String name;
    private final boolean enabled;
    private final boolean passwordExpired;
    private final List<GrantedAuthority> authorities;
    private String passwordHash;

    private AssociationAccount(Long id, String email, String name, String passwordHash, boolean enabled,
                               boolean passwordExpired, List<GrantedAuthority> authorities) {
        this.id = id;
        this.email = email;
        this.name = name;
        this.passwordHash = passwordHash;
        this.enabled = enabled;
        this.passwordExpired = passwordExpired;
        this.authorities = authorities;
    }

    public static AssociationAccount from(Association association, Instant now) {
        String authority = association.isMustChangePassword() ? PASSWORD_CHANGE_REQUIRED : ROLE_ASSOCIATION;
        return new AssociationAccount(association.getId(), association.getEmail(), association.getName(),
                association.getPasswordHash(), association.isEnabled(), association.isPasswordExpired(now),
                List.of(new SimpleGrantedAuthority(authority)));
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getName() {
        return name;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    /** An expired initial password: checked by Spring Security only after the password matched. */
    @Override
    public boolean isCredentialsNonExpired() {
        return !passwordExpired;
    }

    @Override
    public void eraseCredentials() {
        passwordHash = null;
    }
}
