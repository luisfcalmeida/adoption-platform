package io.github.luisfcalmeida.adoptionplatform.security;

import io.github.luisfcalmeida.adoptionplatform.config.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * An account's sessions, as stored by Spring Session (ASVS V7.1.2, V7.4.3, V7.5.2).
 * <p>
 * Sessions are indexed by {@link #principalName(long)}, not by email, so the operator's tools can find
 * them by account id. The session id is the login token and is never shown: each session gets a random
 * {@code handle} at login to refer to it instead.
 * <p>
 * The current session is recognised by its handle, not its id: logging in, the TOTP code and a password change
 * give the session a new id, and the stored copy only gets it at the end of the request.
 */
@Component
public class AccountSessions {

    /** Who may see the session id: nobody. The handle stands in for it in the API. */
    static final String HANDLE = "SESSION_HANDLE";
    static final String CLIENT_IP = "LOGIN_CLIENT_IP";
    static final String USER_AGENT = "LOGIN_USER_AGENT";
    private static final int MAX_USER_AGENT_LENGTH = 200;

    private static final Logger log = LoggerFactory.getLogger(AccountSessions.class);

    /** What the account sees of one of its sessions. */
    public record Info(String handle, Instant loggedInAt, Instant lastActiveAt, String clientIp, String userAgent,
                       boolean current) {
    }

    private final FindByIndexNameSessionRepository<? extends Session> sessions;
    private final ClientIpResolver clientIpResolver;
    private final int maxPerAccount;
    private final SecureRandom random = new SecureRandom();

    public AccountSessions(FindByIndexNameSessionRepository<? extends Session> sessions, ClientIpResolver clientIpResolver,
                           @Value("${app.session.max-per-account:10}") int maxPerAccount) {
        this.sessions = sessions;
        this.clientIpResolver = clientIpResolver;
        this.maxPerAccount = maxPerAccount;
    }

    /** How sessions are indexed (the SPRING_SESSION.PRINCIPAL_NAME column); shared with the operator's tools. */
    public static String principalName(long accountId) {
        return "association:" + accountId;
    }

    /**
     * Labels a session that just logged in, then ends the account's oldest sessions beyond the limit
     * (this one isn't stored yet, so it's never among them).
     */
    public void registerLogin(HttpServletRequest request, long accountId) {
        HttpSession session = request.getSession();
        // A login in a browser that was already logged in reuses its session: its stored copy isn't another session.
        String previousHandle = (String) session.getAttribute(HANDLE);
        session.setAttribute(FindByIndexNameSessionRepository.PRINCIPAL_NAME_INDEX_NAME, principalName(accountId));
        session.setAttribute(HANDLE, newHandle());
        session.setAttribute(CLIENT_IP, clientIpResolver.resolve(request));
        session.setAttribute(USER_AGENT, cleanUserAgent(request.getHeader("User-Agent")));

        List<? extends Session> others = sessionsOf(accountId).values().stream()
                .filter(other -> !other.getId().equals(session.getId()) && !isHandle(other, previousHandle))
                .sorted(Comparator.comparing(Session::getLastAccessedTime))
                .toList();
        int excess = others.size() + 1 - maxPerAccount;
        for (int i = 0; i < excess; i++) {
            sessions.deleteById(others.get(i).getId());
        }
        if (excess > 0) {
            log.info("Session limit reached account={}: ended the {} least recently used", accountId, excess);
        }
    }

    /** The handle of the request's session, or null if it has none. */
    public static String currentHandle(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        return session == null ? null : (String) session.getAttribute(HANDLE);
    }

    /** The current session first, then the most recently used. */
    public List<Info> list(long accountId, String currentHandle) {
        return sessionsOf(accountId).values().stream()
                .map(session -> info(session, currentHandle))
                .sorted(Comparator.comparing(Info::current).reversed().thenComparing(Info::lastActiveAt, Comparator.reverseOrder()))
                .toList();
    }

    /** Ends the account's session with this handle. Empty if there's none (or it's another account's). */
    public Optional<Info> end(long accountId, String handle, String currentHandle) {
        Optional<? extends Session> session = sessionsOf(accountId).values().stream()
                .filter(candidate -> isHandle(candidate, handle))
                .findFirst();
        session.ifPresent(found -> {
            if (!isHandle(found, currentHandle)) {
                sessions.deleteById(found.getId());
            }
        });
        return session.map(found -> info(found, currentHandle));
    }

    /** Ends every session of the account except the current one; returns how many. */
    public int endOthers(long accountId, String currentHandle) {
        int ended = 0;
        for (Session session : sessionsOf(accountId).values()) {
            if (!isHandle(session, currentHandle)) {
                sessions.deleteById(session.getId());
                ended++;
            }
        }
        return ended;
    }

    private static boolean isHandle(Session session, String handle) {
        return handle != null && handle.equals(session.getAttribute(HANDLE));
    }

    private Map<String, ? extends Session> sessionsOf(long accountId) {
        return sessions.findByPrincipalName(principalName(accountId));
    }

    private static Info info(Session session, String currentHandle) {
        return new Info(session.getAttribute(HANDLE), session.getCreationTime(), session.getLastAccessedTime(),
                session.getAttribute(CLIENT_IP), session.getAttribute(USER_AGENT), isHandle(session, currentHandle));
    }

    private String newHandle() {
        byte[] bytes = new byte[16];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** Shown back to the account, so kept short and printable. */
    static String cleanUserAgent(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return null;
        }
        String printable = userAgent.replaceAll("[^\\x20-\\x7E]", "").strip();
        return printable.length() <= MAX_USER_AGENT_LENGTH ? printable : printable.substring(0, MAX_USER_AGENT_LENGTH);
    }
}
