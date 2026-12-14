package io.github.luisfcalmeida.adoptionplatform.config;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class RequestLoggingFilterTest {

    private final RequestLoggingFilter filter = new RequestLoggingFilter(new ClientIpResolver("CF-Connecting-IP"));
    private final Logger logger = (Logger) LoggerFactory.getLogger(RequestLoggingFilter.class);
    private final ListAppender<ILoggingEvent> logLines = new ListAppender<>();

    @BeforeEach
    void captureLogs() {
        logLines.start();
        logger.addAppender(logLines);
    }

    @AfterEach
    void stopCapturing() {
        logger.detachAppender(logLines);
    }

    private static MockHttpServletRequest request() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/animals/1/applications");
        request.setQueryString("email=ana@example.com");
        request.addHeader("CF-Connecting-IP", "203.0.113.7");
        return request;
    }

    @Test
    void returnsAGeneratedRequestIdAndIgnoresTheClientOne() throws Exception {
        MockHttpServletRequest request = request();
        request.addHeader("X-Request-Id", "injected\nvalue");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> { });

        String requestId = response.getHeader("X-Request-Id");
        assertThat(UUID.fromString(requestId)).isNotNull();
        assertThat(requestId).isNotEqualTo("injected\nvalue");
    }

    @Test
    void requestIdIsInTheLoggingContextDuringTheRequestOnly() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> idSeenInsideRequest = new AtomicReference<>();

        filter.doFilter(request(), response, (req, res) -> idSeenInsideRequest.set(MDC.get("requestId")));

        assertThat(idSeenInsideRequest.get()).isEqualTo(response.getHeader("X-Request-Id"));
        assertThat(MDC.get("requestId")).isNull();
    }

    @Test
    void logsOneLineWithMethodPathStatusAndClientIpButNoQueryString() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request(), response, (req, res) -> ((MockHttpServletResponse) res).setStatus(201));

        assertThat(logLines.list).hasSize(1);
        String line = logLines.list.getFirst().getFormattedMessage();
        assertThat(line).startsWith("POST /api/animals/1/applications 201 ").contains("client=203.0.113.7");
        assertThat(line).doesNotContain("ana@example.com", "email=");
    }

    @Test
    void eachRequestGetsADifferentId() throws Exception {
        MockHttpServletResponse first = new MockHttpServletResponse();
        MockHttpServletResponse second = new MockHttpServletResponse();

        filter.doFilter(request(), first, (req, res) -> { });
        filter.doFilter(request(), second, (req, res) -> { });

        assertThat(first.getHeader("X-Request-Id")).isNotEqualTo(second.getHeader("X-Request-Id"));
    }
}
