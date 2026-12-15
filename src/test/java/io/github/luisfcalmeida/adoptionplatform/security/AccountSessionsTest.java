package io.github.luisfcalmeida.adoptionplatform.security;

import io.github.luisfcalmeida.adoptionplatform.config.ClientIpResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.MapSession;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AccountSessionsTest {

    private static final long ACCOUNT = 1L;
    private static final Instant T0 = Instant.parse("2026-12-15T10:00:00Z");

    @SuppressWarnings("unchecked")
    private final FindByIndexNameSessionRepository<MapSession> repository = mock(FindByIndexNameSessionRepository.class);
    private final ClientIpResolver clientIpResolver = mock(ClientIpResolver.class);
    private final AccountSessions accountSessions = new AccountSessions(repository, clientIpResolver, 3);
    /** The sessions the repository holds for the account, by id. */
    private final Map<String, MapSession> stored = new LinkedHashMap<>();

    @BeforeEach
    void setUp() {
        when(repository.findByPrincipalName("association:1")).thenAnswer(invocation -> new LinkedHashMap<>(stored));
        doAnswer(invocation -> stored.remove(invocation.<String>getArgument(0))).when(repository).deleteById(anyString());
        when(clientIpResolver.resolve(org.mockito.ArgumentMatchers.any())).thenReturn("198.51.100.7");
    }

    private MapSession storedSession(String id, String handle, int minutesAfterT0) {
        MapSession session = new MapSession(id);
        session.setCreationTime(T0);
        session.setLastAccessedTime(T0.plusSeconds(60L * minutesAfterT0));
        session.setAttribute(AccountSessions.HANDLE, handle);
        session.setAttribute(AccountSessions.CLIENT_IP, "203.0.113.1");
        session.setAttribute(AccountSessions.USER_AGENT, "Firefox");
        stored.put(id, session);
        return session;
    }

    @Test
    void loginIndexesTheSessionByAccountIdAndLabelsIt() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0)\u0007");

        accountSessions.registerLogin(request, ACCOUNT);

        var session = request.getSession();
        assertThat(session.getAttribute(FindByIndexNameSessionRepository.PRINCIPAL_NAME_INDEX_NAME)).isEqualTo("association:1");
        assertThat((String) session.getAttribute(AccountSessions.HANDLE)).matches("[A-Za-z0-9_-]{22}")
                .isNotEqualTo(session.getId());
        assertThat(session.getAttribute(AccountSessions.CLIENT_IP)).isEqualTo("198.51.100.7");
        assertThat(session.getAttribute(AccountSessions.USER_AGENT)).isEqualTo("Mozilla/5.0 (Windows NT 10.0)");
    }

    @Test
    void loginBeyondTheLimitEndsTheLeastRecentlyUsedSessions() {
        storedSession("a", "ha", 5);
        storedSession("b", "hb", 1);
        storedSession("c", "hc", 9);

        accountSessions.registerLogin(new MockHttpServletRequest(), ACCOUNT);

        assertThat(stored).containsOnlyKeys("a", "c");
    }

    @Test
    void loginUnderTheLimitEndsNothing() {
        storedSession("a", "ha", 5);
        storedSession("b", "hb", 1);

        accountSessions.registerLogin(new MockHttpServletRequest(), ACCOUNT);

        assertThat(stored).containsOnlyKeys("a", "b");
    }

    @Test
    void listsTheCurrentSessionFirstThenTheMostRecentWithoutSessionIds() {
        storedSession("a", "ha", 5);
        storedSession("b", "hb", 1);
        storedSession("c", "hc", 9);

        var sessions = accountSessions.list(ACCOUNT, "hb");

        assertThat(sessions).extracting(AccountSessions.Info::handle).containsExactly("hb", "hc", "ha");
        assertThat(sessions).extracting(AccountSessions.Info::current).containsExactly(true, false, false);
        assertThat(sessions.getFirst().clientIp()).isEqualTo("203.0.113.1");
        assertThat(sessions).extracting(AccountSessions.Info::handle).doesNotContain("a", "b", "c");
    }

    @Test
    void endsAnotherSessionByHandle() {
        storedSession("a", "ha", 5);
        storedSession("b", "hb", 1);

        assertThat(accountSessions.end(ACCOUNT, "ha", "hb")).hasValueSatisfying(info -> assertThat(info.current()).isFalse());

        assertThat(stored).containsOnlyKeys("b");
    }

    @Test
    void doesNotEndTheCurrentSessionByHandle() {
        storedSession("b", "hb", 1);

        assertThat(accountSessions.end(ACCOUNT, "hb", "hb")).hasValueSatisfying(info -> assertThat(info.current()).isTrue());

        assertThat(stored).containsOnlyKeys("b");
    }

    @Test
    void unknownHandleEndsNothing() {
        storedSession("a", "ha", 5);

        assertThat(accountSessions.end(ACCOUNT, "nope", "hb")).isEmpty();
        assertThat(stored).containsOnlyKeys("a");
    }

    @Test
    void endsEveryOtherSession() {
        storedSession("a", "ha", 5);
        storedSession("b", "hb", 1);
        storedSession("c", "hc", 9);

        assertThat(accountSessions.endOthers(ACCOUNT, "hb")).isEqualTo(2);

        assertThat(stored).containsOnlyKeys("b");
    }

    /** A password change gives the session a new id; the stored copy still has the old one until the request ends. */
    @Test
    void theCurrentSessionIsKnownByItsHandleNotItsId() {
        storedSession("old-id-of-current", "hb", 1);
        storedSession("c", "hc", 9);

        assertThat(accountSessions.endOthers(ACCOUNT, "hb")).isEqualTo(1);
        assertThat(accountSessions.list(ACCOUNT, "hb").getFirst().current()).isTrue();

        assertThat(stored).containsOnlyKeys("old-id-of-current");
    }

    @Test
    void loggingInAgainInTheSameBrowserDoesNotEndItsOwnSession() {
        storedSession("a", "ha", 0);
        storedSession("b", "hb", 5);
        storedSession("c", "hc", 9);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.getSession().setAttribute(AccountSessions.HANDLE, "ha");

        accountSessions.registerLogin(request, ACCOUNT);

        assertThat(stored).as("a is this browser's own session, so the limit of 3 isn't exceeded").containsOnlyKeys("a", "b", "c");
    }

    @Test
    void withoutAHandleNothingCountsAsCurrent() {
        storedSession("a", "ha", 5);

        assertThat(accountSessions.endOthers(ACCOUNT, null)).isEqualTo(1);
    }

    @Test
    void userAgentIsShortenedAndCleaned() {
        assertThat(AccountSessions.cleanUserAgent(null)).isNull();
        assertThat(AccountSessions.cleanUserAgent("  ")).isNull();
        assertThat(AccountSessions.cleanUserAgent("x".repeat(500))).hasSize(200);
        assertThat(AccountSessions.cleanUserAgent("a\r\nb‮c")).isEqualTo("abc");
    }
}
