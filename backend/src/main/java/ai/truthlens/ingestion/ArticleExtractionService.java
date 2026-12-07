package ai.truthlens.ingestion;

import ai.truthlens.exception.DomainExceptions;
import ai.truthlens.exception.TruthLensException;
import ai.truthlens.validation.UrlSecurityValidator;
import org.apache.hc.client5.http.DnsResolver;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.util.Timeout;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.net.*;
import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.util.*;

@Service
public class ArticleExtractionService {
    private static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final int MAX_REDIRECTS = 3;
    private final UrlSecurityValidator validator;
    private final Fetcher testFetcher;
    @Autowired public ArticleExtractionService(UrlSecurityValidator validator) { this(validator, null); }
    public ArticleExtractionService(UrlSecurityValidator validator, Fetcher fetcher) { this.validator = validator; this.testFetcher = fetcher; }
    @FunctionalInterface public interface Fetcher { FetchResult fetch(URI uri); }

    /** The resolver used by the actual socket rejects every mixed public/private DNS answer. */
    public static final class PublicDnsResolver implements DnsResolver {
        private final UrlSecurityValidator.DnsResolver resolver;
        public PublicDnsResolver() { this(InetAddress::getAllByName); }
        public PublicDnsResolver(UrlSecurityValidator.DnsResolver resolver) { this.resolver = resolver; }
        @Override public InetAddress[] resolve(String host) throws UnknownHostException {
            InetAddress[] addresses = resolver.resolve(host);
            if (addresses == null || addresses.length == 0 || Arrays.stream(addresses).anyMatch(UrlSecurityValidator::isBlockedAddress))
                throw new UnknownHostException("Destination is not publicly routable");
            return addresses;
        }
        @Override public String resolveCanonicalHostname(String host) { return host; }
    }

    public IngestionPreview extract(String rawUrl) {
        URI current = validator.validateExternalUrl(rawUrl);
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            if (current.getPort() != -1 && current.getPort() != (current.getScheme().equalsIgnoreCase("https") ? 443 : 80))
                throw DomainExceptions.badRequest("Only standard HTTP and HTTPS ports are supported");
            FetchResult result = testFetcher == null ? fetch(current) : testFetcher.fetch(current);
            if (result.status() >= 300 && result.status() < 400) {
                if (hop == MAX_REDIRECTS || result.location() == null) throw DomainExceptions.badRequest("Too many redirects or missing redirect destination");
                try {
                    URI next = validator.validateExternalUrl(current.resolve(result.location()).toString());
                    if ("https".equalsIgnoreCase(current.getScheme()) && !"https".equalsIgnoreCase(next.getScheme()))
                        throw DomainExceptions.badRequest("HTTPS redirects to HTTP are not supported");
                    current = next;
                }
                catch (IllegalArgumentException ex) { throw DomainExceptions.badRequest("Invalid redirect destination"); }
                continue;
            }
            if (result.status() != 200) throw DomainExceptions.badRequest("Article could not be retrieved; the site may require access or be unavailable");
            if (result.contentType() == null || !(result.contentType().toLowerCase(Locale.ROOT).startsWith("text/html") || result.contentType().toLowerCase(Locale.ROOT).startsWith("application/xhtml+xml")))
                throw DomainExceptions.badRequest("URL does not provide a supported HTML article");
            return parseHtml(current.toString(), result.body());
        }
        throw DomainExceptions.badRequest("Too many redirects");
    }

    public record FetchResult(int status, String location, String contentType, byte[] body) {}
    private FetchResult fetch(URI uri) {
        var conn = PoolingHttpClientConnectionManagerBuilder.create().setDnsResolver(new PublicDnsResolver())
                .setDefaultConnectionConfig(ConnectionConfig.custom().setConnectTimeout(Timeout.ofSeconds(5)).setSocketTimeout(Timeout.ofSeconds(5)).build()).build();
        try (var client = HttpClients.custom().setConnectionManager(conn).disableRedirectHandling().disableAutomaticRetries()
                .setConnectionReuseStrategy((request, response, context) -> false).disableCookieManagement().disableContentCompression().setDefaultRequestConfig(RequestConfig.custom().setResponseTimeout(Timeout.ofSeconds(5)).build()).build()) {
            var request = new HttpGet(uri); request.setHeader("Accept", "text/html, application/xhtml+xml"); request.setHeader("Accept-Encoding", "identity");
            return client.execute(request, response -> {
                int status = response.getCode();
                var location = response.getFirstHeader("Location"); var type = response.getFirstHeader("Content-Type");
                var encoding = response.getFirstHeader("Content-Encoding");
                if (encoding != null && !"identity".equalsIgnoreCase(encoding.getValue())) throw DomainExceptions.badRequest("Compressed article responses are not supported");
                var entity = response.getEntity();
                if (entity == null) return new FetchResult(status, location == null ? null : location.getValue(), type == null ? null : type.getValue(), new byte[0]);
                if (entity.getContentLength() > MAX_BYTES) throw DomainExceptions.badRequest("Article exceeds the response size limit");
                try (InputStream in = entity.getContent()) {
                    return new FetchResult(status, location == null ? null : location.getValue(), type == null ? null : type.getValue(), readBounded(in, MAX_BYTES));
                }
            });
        } catch (TruthLensException ex) { throw ex; }
        catch (Exception ex) { throw DomainExceptions.badRequest("Unable to retrieve article safely; check the URL and try again"); }
    }

    public static byte[] readBounded(InputStream in, int limit) throws java.io.IOException {
        long deadline = System.nanoTime() + 20_000_000_000L;
        ByteArrayOutputStream out = new ByteArrayOutputStream(); byte[] buffer = new byte[8192]; int n;
        while ((n = in.read(buffer)) != -1) {
            if (System.nanoTime() > deadline) throw DomainExceptions.badRequest("Article download timed out");
            if (out.size() + n > limit) throw DomainExceptions.badRequest("Article exceeds the response size limit");
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }

    public IngestionPreview parseHtml(String url, byte[] bytes) {
        Document doc;
        try { doc = Jsoup.parse(new ByteArrayInputStream(bytes), null, url); }
        catch (java.io.IOException ex) { throw DomainExceptions.badRequest("Article content could not be decoded"); }
        String title = doc.title();
        Element author = doc.selectFirst("meta[name=author],meta[property=article:author]");
        Element published = doc.selectFirst("meta[property=article:published_time],meta[name=date]");
        String authorText = author == null ? null : author.attr("content");
        String publishedText = published == null ? null : published.attr("content");
        doc.select("script,style,noscript,nav,header,footer,aside,form,iframe,[role=navigation],.advertisement,.advert,.ads").remove();
        Element main = doc.selectFirst("article,main,[role=main]");
        if (main == null) main = doc.body();
        if (main == null) throw DomainExceptions.badRequest("No readable article content found");
        String text = main.text().trim();
        if (text.length() < 20) throw DomainExceptions.badRequest("No readable article content found; this website may not be supported");
        if (text.length() > 100_000) throw DomainExceptions.badRequest("Article is too long to preview; choose a shorter article or excerpt");
        var warnings = new ArrayList<String>();
        warnings.add("Extracted article text may contain navigation or omit content; review it before verifying.");
        if (text.length() > 15000) warnings.add("Text exceeds the verification limit; edit it to 15,000 characters or fewer.");
        String language = LanguageHint.detect(text);
        if (language.equals("unknown")) warnings.add("Language could not be identified reliably; select it manually.");
        return new IngestionPreview("URL", text, url, null, title, authorText, publishedText, language, Instant.now(), warnings, List.of());
    }
}
