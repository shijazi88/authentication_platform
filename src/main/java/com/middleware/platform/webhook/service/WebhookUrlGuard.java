package com.middleware.platform.webhook.service;

import com.middleware.platform.common.error.ApplicationException;
import com.middleware.platform.common.error.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.net.*;
import java.util.Locale;

/**
 * Stops webhooks being used to reach inside our network (SSRF). The servers
 * sit on the MOI VPN, the Docker network and the managed-database VPC, so a
 * provider-supplied URL must resolve only to public addresses. Checked when
 * the URL is registered and again before every delivery (DNS can change).
 */
@Component
@RequiredArgsConstructor
public class WebhookUrlGuard {

    private final WebhookProperties props;

    public URI check(String url) {
        URI uri;
        try {
            uri = new URI(url == null ? "" : url.trim());
        } catch (URISyntaxException e) {
            throw refused("The webhook URL is not valid");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("https") && !(scheme.equals("http") && !props.requireHttpsOrDefault())) {
            throw refused("The webhook URL must use https");
        }
        if (uri.getHost() == null || uri.getHost().isBlank() || uri.getRawUserInfo() != null || uri.getRawFragment() != null) {
            throw refused("The webhook URL must be a plain https://host/path address");
        }
        if (!props.allowPrivateTargetsOrDefault()) {
            InetAddress[] addresses;
            try {
                addresses = InetAddress.getAllByName(uri.getHost());
            } catch (UnknownHostException e) {
                throw refused("The webhook host could not be resolved");
            }
            for (InetAddress a : addresses) {
                if (!isPublic(a)) throw refused("The webhook URL must point to a public internet address");
            }
        }
        return uri;
    }

    static boolean isPublic(InetAddress a) {
        if (a.isAnyLocalAddress() || a.isLoopbackAddress() || a.isLinkLocalAddress() || a.isSiteLocalAddress()
                || a.isMulticastAddress()) {
            return false;
        }
        byte[] b = a.getAddress();
        if (b.length == 4) {
            int first = b[0] & 0xff, second = b[1] & 0xff;
            if (first == 0) return false;                                   // 0.0.0.0/8
            if (first == 100 && second >= 64 && second <= 127) return false; // 100.64.0.0/10 carrier-grade NAT
            if (first == 192 && second == 0 && (b[2] & 0xff) == 0) return false; // 192.0.0.0/24
            if (first >= 224) return false;                                 // multicast and reserved
            return true;
        }
        if ((b[0] & 0xfe) == 0xfc) return false;                            // fc00::/7 unique local
        if (a instanceof Inet6Address v6 && v6.isIPv4CompatibleAddress()) return false;
        // IPv4-mapped IPv6 (::ffff:a.b.c.d) is returned by Java as Inet4Address, so it was checked above.
        return true;
    }

    private static ApplicationException refused(String message) {
        return new ApplicationException(ErrorCode.VALIDATION_FAILED, message);
    }
}
