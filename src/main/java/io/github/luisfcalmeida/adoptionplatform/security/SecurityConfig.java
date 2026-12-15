package io.github.luisfcalmeida.adoptionplatform.security;

import io.github.luisfcalmeida.adoptionplatform.config.ClientIpResolver;
import io.github.luisfcalmeida.adoptionplatform.config.FrontendController;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfException;

import java.time.Clock;
import java.util.List;

import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.security.authorization.AllAuthoritiesAuthorizationManager.hasAllAuthorities;
import static org.springframework.security.authorization.AuthorizationManagers.anyOf;

/**
 * Who may call what. Deny by default: anything not listed below is refused.
 * <ul>
 *   <li>Public: browsing animals, submitting an application, getting a CSRF token, logging in, Swagger, photos.</li>
 *   <li>Password accepted (any account): who am I, enter the TOTP code, log out.</li>
 *   <li>Change password: with the initial password ({@code PASSWORD_CHANGE_REQUIRED}), or after the TOTP code,
 *       so a stolen password alone can't take over an account.</li>
 *   <li>Set up TOTP: password accepted and already changed ({@code ROLE_ASSOCIATION}).</li>
 *   <li>Everything else under {@code /api/**}: {@code ROLE_ASSOCIATION} plus both factors, password and TOTP
 *       (ASVS V6.3.3).</li>
 * </ul>
 * Errors: not logged in → 401, logged in but not allowed (or a missing CSRF token) → 403, both in the
 * {@code ErrorResponse} format via {@code /error}. Security headers stay in {@code SecurityHeadersFilter}.
 */
@Configuration
public class SecurityConfig {

    /** Sent with the logout answer (ASVS V14.3.1). */
    static final String CLEAR_SITE_DATA = "\"cache\", \"cookies\", \"storage\"";

    public static final String CSRF_COOKIE_NAME = "__Host-XSRF-TOKEN";
    public static final String CSRF_HEADER_NAME = "X-XSRF-TOKEN";

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    /** A password changed by the association, and both factors proven in this session. */
    private static final AuthorizationManager<RequestAuthorizationContext> FULL_ACCESS = hasAllAuthorities(
            AssociationAccount.ROLE_ASSOCIATION, AssociationAccount.FACTOR_PASSWORD, AssociationAccount.FACTOR_TOTP);

    /**
     * The CSRF token lives in a cookie that JavaScript can read (it's not a secret from the page itself) and
     * must be sent back in the {@value #CSRF_HEADER_NAME} header. A page on another site can't read it.
     */
    @Bean
    public CookieCsrfTokenRepository csrfTokenRepository() {
        CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        repository.setCookieName(CSRF_COOKIE_NAME);
        repository.setHeaderName(CSRF_HEADER_NAME);
        repository.setCookiePath("/");
        repository.setCookieCustomizer(cookie -> cookie.secure(true).sameSite("Lax"));
        return repository;
    }

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }

    /** Where the logged-in user is kept between requests: the HTTP session, which Spring Session stores in Postgres. */
    @Bean
    public SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    /** At login: a new session id (no session fixation) and a new CSRF token. */
    @Bean
    public SessionAuthenticationStrategy sessionAuthenticationStrategy(CookieCsrfTokenRepository csrfTokenRepository) {
        return new CompositeSessionAuthenticationStrategy(List.of(
                new ChangeSessionIdAuthenticationStrategy(),
                new CsrfAuthenticationStrategy(csrfTokenRepository)));
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, CookieCsrfTokenRepository csrfTokenRepository,
                                                   SecurityContextRepository securityContextRepository,
                                                   ClientIpResolver clientIpResolver, Clock clock) {
        http
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers(GET, "/api/animals", "/api/animals/*").permitAll()
                        .requestMatchers(POST, "/api/animals/*/applications").permitAll()
                        .requestMatchers(GET, "/api/auth/csrf").permitAll()
                        .requestMatchers(POST, "/api/auth/login").permitAll()
                        .requestMatchers(GET, "/api/auth/me").hasAuthority(AssociationAccount.FACTOR_PASSWORD)
                        .requestMatchers(POST, "/api/auth/totp").hasAuthority(AssociationAccount.FACTOR_PASSWORD)
                        .requestMatchers(POST, "/api/auth/totp/setup", "/api/auth/totp/setup/confirm")
                        .access(hasAllAuthorities(AssociationAccount.ROLE_ASSOCIATION, AssociationAccount.FACTOR_PASSWORD))
                        .requestMatchers(POST, "/api/auth/password").access(anyOf(
                                hasAllAuthorities(AssociationAccount.PASSWORD_CHANGE_REQUIRED, AssociationAccount.FACTOR_PASSWORD),
                                FULL_ACCESS))
                        .requestMatchers("/api/**").access(FULL_ACCESS)
                        // The React app's pages (FrontendController) and its build files. The association pages are
                        // open too: they only show the app, which asks the API (and its rules) for everything.
                        .requestMatchers(GET, FrontendController.PAGES).permitAll()
                        .requestMatchers(GET, "/index.html", "/assets/**", "/favicon.svg").permitAll()
                        .requestMatchers(GET, "/images/**", "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs", "/v3/api-docs/**").permitAll()
                        .requestMatchers("/error").permitAll()
                        .anyRequest().denyAll())
                .csrf(csrf -> csrf.spa().csrfTokenRepository(csrfTokenRepository))
                .securityContext(context -> context.securityContextRepository(securityContextRepository))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, exception) ->
                                response.sendError(HttpStatus.UNAUTHORIZED.value()))
                        .accessDeniedHandler(accessDeniedHandler(clientIpResolver)))
                .logout(logout -> logout
                        .logoutUrl("/api/auth/logout")
                        .logoutSuccessHandler((request, response, authentication) -> {
                            if (authentication != null) {
                                log.info("Logout account={} client={}", accountId(authentication), clientIpResolver.resolve(request));
                            }
                            // The browser drops everything it kept for this site: cookies, storage and cached responses.
                            response.setHeader("Clear-Site-Data", CLEAR_SITE_DATA);
                            response.setStatus(HttpStatus.NO_CONTENT.value());
                        }))
                .addFilterAfter(new AbsoluteSessionTimeoutFilter(clock), SecurityContextHolderFilter.class)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .headers(AbstractHttpConfigurer::disable);
        return http.build();
    }

    private static AccessDeniedHandler accessDeniedHandler(ClientIpResolver clientIpResolver) {
        return (request, response, exception) -> {
            String reason = exception instanceof CsrfException ? "missing or invalid CSRF token" : "not allowed";
            log.warn("Access denied ({}): {} {} account={} client={}", reason, request.getMethod(),
                    request.getRequestURI(), accountId(SecurityContextHolder.getContext().getAuthentication()),
                    clientIpResolver.resolve(request));
            response.sendError(HttpStatus.FORBIDDEN.value());
        };
    }

    static String accountId(Authentication authentication) {
        return authentication != null && authentication.getPrincipal() instanceof AssociationAccount account
                ? account.getId().toString() : "anonymous";
    }
}
