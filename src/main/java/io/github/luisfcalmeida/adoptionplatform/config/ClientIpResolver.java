package io.github.luisfcalmeida.adoptionplatform.config;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.regex.Pattern;

/**
 * Finds the IP address of the client that made the request.
 * <p>
 * In production, requests pass through Cloudflare and Render's proxy, so the TCP address is the proxy's.
 * Cloudflare always overwrites {@code CF-Connecting-IP} with the address that connected to it, so a client
 * can't forge it. {@code X-Forwarded-For} is never trusted: its first value is whatever the client sent.
 * The header name is configurable ({@code CLIENT_IP_HEADER}) in case the hosting setup changes.
 */
@Component
public class ClientIpResolver {

    /** Characters an IPv4 or IPv6 address can contain. Anything else is ignored, which also keeps logs clean. */
    private static final Pattern IP_ADDRESS = Pattern.compile("^[0-9A-Fa-f:.]{2,45}$");

    private final String clientIpHeader;

    public ClientIpResolver(@Value("${app.client-ip-header:CF-Connecting-IP}") String clientIpHeader) {
        this.clientIpHeader = clientIpHeader;
    }

    public String resolve(HttpServletRequest request) {
        String headerValue = clientIpHeader.isBlank() ? null : request.getHeader(clientIpHeader);
        if (headerValue != null && IP_ADDRESS.matcher(headerValue.trim()).matches()) {
            return headerValue.trim();
        }
        return request.getRemoteAddr();
    }
}
