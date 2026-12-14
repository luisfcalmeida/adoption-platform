package io.github.luisfcalmeida.adoptionplatform.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class ClientIpResolverTest {

    private final ClientIpResolver resolver = new ClientIpResolver("CF-Connecting-IP");

    private static MockHttpServletRequest requestFrom(String remoteAddr) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(remoteAddr);
        return request;
    }

    @Test
    void usesTheConfiguredHeaderWhenPresent() {
        MockHttpServletRequest request = requestFrom("10.0.0.5");
        request.addHeader("CF-Connecting-IP", "203.0.113.7");

        assertThat(resolver.resolve(request)).isEqualTo("203.0.113.7");
    }

    @Test
    void acceptsIpv6Addresses() {
        MockHttpServletRequest request = requestFrom("10.0.0.5");
        request.addHeader("CF-Connecting-IP", "2001:db8::1");

        assertThat(resolver.resolve(request)).isEqualTo("2001:db8::1");
    }

    @Test
    void fallsBackToTheTcpAddressWithoutTheHeader() {
        assertThat(resolver.resolve(requestFrom("198.51.100.9"))).isEqualTo("198.51.100.9");
    }

    @Test
    void neverTrustsXForwardedFor() {
        MockHttpServletRequest request = requestFrom("198.51.100.9");
        request.addHeader("X-Forwarded-For", "1.2.3.4");

        assertThat(resolver.resolve(request)).isEqualTo("198.51.100.9");
    }

    @ParameterizedTest
    @ValueSource(strings = {"evil.example", "1.2.3.4\nFAKE LOG LINE", "1.2.3.4, 5.6.7.8", "<script>", ""})
    void ignoresHeaderValuesThatAreNotIpAddresses(String value) {
        MockHttpServletRequest request = requestFrom("198.51.100.9");
        request.addHeader("CF-Connecting-IP", value);

        assertThat(resolver.resolve(request)).isEqualTo("198.51.100.9");
    }

    @Test
    void blankHeaderNameMeansTcpAddressOnly() {
        ClientIpResolver tcpOnly = new ClientIpResolver("");
        MockHttpServletRequest request = requestFrom("198.51.100.9");
        request.addHeader("CF-Connecting-IP", "203.0.113.7");

        assertThat(tcpOnly.resolve(request)).isEqualTo("198.51.100.9");
    }
}
