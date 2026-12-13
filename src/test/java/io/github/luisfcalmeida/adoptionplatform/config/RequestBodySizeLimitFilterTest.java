package io.github.luisfcalmeida.adoptionplatform.config;

import io.github.luisfcalmeida.adoptionplatform.exception.RequestBodyTooLargeException;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RequestBodySizeLimitFilterTest {

    private final RequestBodySizeLimitFilter filter = new RequestBodySizeLimitFilter();

    private static final int OVER_LIMIT = (int) RequestBodySizeLimitFilter.MAX_BODY_BYTES + 1;

    @Test
    void declaredContentLengthOverTheLimitIsRejectedWith413BeforeReading() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/animals");
        request.setContent(new byte[OVER_LIMIT]);
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean chainCalled = new AtomicBoolean(false);

        filter.doFilter(request, response, (req, res) -> chainCalled.set(true));

        assertThat(response.getStatus()).isEqualTo(413);
        assertThat(chainCalled).isFalse();
    }

    @Test
    void bodyWithoutContentLengthIsStoppedOnceItPassesTheLimit() {
        MockHttpServletRequest request = chunkedRequest(new byte[OVER_LIMIT]);
        FilterChain readEverything = (req, res) -> req.getInputStream().readAllBytes();

        assertThatThrownBy(() -> filter.doFilter(request, new MockHttpServletResponse(), readEverything))
                .isInstanceOf(RequestBodyTooLargeException.class);
    }

    @Test
    void bodyAtTheLimitPassesThroughUnchanged() throws Exception {
        int atLimit = (int) RequestBodySizeLimitFilter.MAX_BODY_BYTES;
        MockHttpServletRequest request = chunkedRequest(new byte[atLimit]);
        AtomicInteger bytesSeen = new AtomicInteger();

        filter.doFilter(request, new MockHttpServletResponse(),
                (req, res) -> bytesSeen.set(req.getInputStream().readAllBytes().length));

        assertThat(bytesSeen).hasValue(atLimit);
    }

    /** A request whose body has no Content-Length, like a chunked upload. */
    private static MockHttpServletRequest chunkedRequest(byte[] body) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/animals") {
            @Override
            public long getContentLengthLong() {
                return -1;
            }
        };
        request.setContent(body);
        return request;
    }
}
