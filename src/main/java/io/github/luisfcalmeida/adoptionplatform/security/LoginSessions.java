package io.github.luisfcalmeida.adoptionplatform.security;

import io.github.luisfcalmeida.adoptionplatform.entity.Association;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.FactorGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;

/**
 * Stores a login in the session and upgrades it when the association proves another factor or changes its
 * password. Each time the session gets a new id and a new CSRF token (no session fixation across factors).
 */
@Component
public class LoginSessions {

    private final SecurityContextHolderStrategy securityContextHolder = SecurityContextHolder.getContextHolderStrategy();
    private final SessionAuthenticationStrategy sessionAuthenticationStrategy;
    private final SecurityContextRepository securityContextRepository;
    private final Clock clock;

    public LoginSessions(SessionAuthenticationStrategy sessionAuthenticationStrategy,
                         SecurityContextRepository securityContextRepository, Clock clock) {
        this.sessionAuthenticationStrategy = sessionAuthenticationStrategy;
        this.securityContextRepository = securityContextRepository;
        this.clock = clock;
    }

    /** Spring Security doesn't store a login made in a controller by itself. */
    public void start(Authentication authentication, HttpServletRequest request, HttpServletResponse response) {
        sessionAuthenticationStrategy.onAuthentication(authentication, request, response);
        SecurityContext context = securityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        securityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);
    }

    /**
     * The same login with the association's current state (e.g. no more PASSWORD_CHANGE_REQUIRED), keeping the
     * factors already proven and adding {@code newFactor} if not null.
     */
    public void refresh(Association association, String newFactor, HttpServletRequest request, HttpServletResponse response) {
        AssociationAccount account = AssociationAccount.from(association, clock.instant());
        account.eraseCredentials();
        List<GrantedAuthority> authorities = new ArrayList<>(account.getAuthorities());
        Authentication current = securityContextHolder.getContext().getAuthentication();
        current.getAuthorities().stream()
                .filter(authority -> authority.getAuthority().startsWith(AssociationAccount.FACTOR_PREFIX))
                .forEach(authorities::add);
        if (newFactor != null && !hasAuthority(current, newFactor)) {
            authorities.add(FactorGrantedAuthority.fromAuthority(newFactor));
        }
        start(UsernamePasswordAuthenticationToken.authenticated(account, null, authorities), request, response);
    }

    public static boolean hasAuthority(Authentication authentication, String authority) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(granted -> granted.getAuthority().equals(authority));
    }
}
