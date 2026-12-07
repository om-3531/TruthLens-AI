package ai.truthlens.validation;

import ai.truthlens.exception.DomainExceptions;
import org.springframework.stereotype.Component;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;
import java.util.Set;

/**
 * Validates external URLs against SSRF, private network access, unsafe schemes, and metadata endpoints.
 */
@Component
public class UrlSecurityValidator {

    private static final Set<String> ALLOWED_SCHEMES = Set.of("http", "https");
    private static final Set<String> BLOCKED_HOSTS = Set.of(
            "localhost", "localhost.localdomain", "metadata.google.internal", "metadata"
    );

    @FunctionalInterface
    public interface DnsResolver {
        InetAddress[] resolve(String host) throws UnknownHostException;
    }

    private final DnsResolver dnsResolver;

    public UrlSecurityValidator() {
        this(InetAddress::getAllByName);
    }

    public UrlSecurityValidator(DnsResolver dnsResolver) {
        this.dnsResolver = dnsResolver;
    }

    public URI validateExternalUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw DomainExceptions.badRequest("URL cannot be empty");
        }
        if (rawUrl.length() > 2048) {
            throw DomainExceptions.badRequest("URL exceeds maximum allowed length");
        }

        URI uri;
        try {
            uri = URI.create(rawUrl.trim());
        } catch (IllegalArgumentException ex) {
            throw DomainExceptions.badRequest("Invalid URL syntax");
        }

        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!ALLOWED_SCHEMES.contains(scheme)) {
            throw DomainExceptions.badRequest("Only HTTP and HTTPS URLs are permitted");
        }

        if (uri.getRawUserInfo() != null) {
            throw DomainExceptions.badRequest("URLs containing embedded credentials are not permitted");
        }

        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw DomainExceptions.badRequest("URL must contain a valid host");
        }

        String normalizedHost = host.toLowerCase(Locale.ROOT);
        if (BLOCKED_HOSTS.contains(normalizedHost) || normalizedHost.endsWith(".internal") || normalizedHost.endsWith(".local")) {
            throw DomainExceptions.badRequest("Access to internal or local hostnames is blocked");
        }

        try {
            InetAddress[] addresses = dnsResolver.resolve(host);
            if (addresses == null || addresses.length == 0) {
                throw DomainExceptions.badRequest("Unable to resolve URL host");
            }
            for (InetAddress address : addresses) {
                if (isBlockedAddress(address)) {
                    throw DomainExceptions.badRequest("Access to private, loopback, or metadata network ranges is blocked");
                }
            }
        } catch (UnknownHostException ex) {
            throw DomainExceptions.badRequest("Unable to resolve URL host");
        }

        return uri;
    }

    public static boolean isBlockedAddress(InetAddress address) {
        if (address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            return true;
        }

        byte[] raw = address.getAddress();
        if (raw.length == 4) {
            int b0 = raw[0] & 0xFF;
            int b1 = raw[1] & 0xFF;
            // 0.0.0.0/8, 100.64.0.0/10 (CGNAT), 169.254.0.0/16 (Link-local/Metadata), 192.0.0.0/24, 198.18.0.0/15
            if (b0 == 0) return true;
            if (b0 == 100 && b1 >= 64 && b1 <= 127) return true;
            if (b0 == 169 && b1 == 254) return true;
            if (b0 == 198 && (b1 == 18 || b1 == 19)) return true;
            int b2 = raw[2] & 0xFF;
            if (b0 == 192 && b1 == 0 && (b2 == 0 || b2 == 2)) return true;
            if (b0 == 198 && b1 == 51 && b2 == 100) return true;
            if (b0 == 203 && b1 == 0 && b2 == 113) return true;
            if (b0 >= 224) return true;
        } else if (address instanceof Inet6Address) {
            int firstByte = raw[0] & 0xFF;
            // Unique local fc00::/7
            if ((firstByte & 0xFE) == 0xFC) {
                return true;
            }
            // Only global unicast, excluding special-purpose and documentation prefixes.
            if ((firstByte & 0xE0) != 0x20) return true;
            if (firstByte == 0x20 && (raw[1] & 0xFF) == 0x02) return true; // 6to4 can tunnel private IPv4.
            if (firstByte == 0x20 && (raw[1] & 0xFF) == 0x01 && (raw[2] & 0xFE) == 0) return true;
            if (firstByte == 0x20 && (raw[1] & 0xFF) == 0x01 && (raw[2] & 0xFF) == 0x0d && (raw[3] & 0xFF) == 0xb8) return true;
        }
        return false;
    }
}

