package io.github.luisfcalmeida.adoptionplatform.dto;

import io.github.luisfcalmeida.adoptionplatform.security.AccountSessions;

import java.time.Instant;

/**
 * One of the logged-in association's sessions. {@code id} is a handle for ending it, not the session id
 * (which is the login token and is never shown). {@code clientIp} and {@code userAgent} are from the login.
 */
public record SessionResponse(String id, Instant loggedInAt, Instant lastActiveAt, String clientIp, String userAgent,
                              boolean current) {

    public static SessionResponse from(AccountSessions.Info info) {
        return new SessionResponse(info.handle(), info.loggedInAt(), info.lastActiveAt(), info.clientIp(), info.userAgent(),
                info.current());
    }
}
