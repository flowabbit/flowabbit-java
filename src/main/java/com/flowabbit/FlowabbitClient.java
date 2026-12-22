package com.flowabbit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.flowabbit.http.HttpClient;
import com.flowabbit.http.HttpResponse;
import com.flowabbit.http.JdkHttpClient;
import com.flowabbit.resources.bms.BmsResource;
import com.flowabbit.resources.doc.DocResource;
import com.flowabbit.resources.tms.TmsResource;
import com.flowabbit.runtime.AccessToken;
import com.flowabbit.runtime.Clock;
import com.flowabbit.runtime.RateLimitInfo;
import com.flowabbit.runtime.RetryPolicy;
import com.flowabbit.runtime.SystemClock;
import com.flowabbit.runtime.TokenManager;
import com.flowabbit.runtime.errors.FlowabbitNetworkError;
import com.flowabbit.runtime.errors.ErrorMapper;

import java.net.URI;
import java.net.URISyntaxException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Entry class wiring the runtime helpers + resource namespaces.
 *
 * <p>Every Open API operation has a method: {@link #me()} plus the
 * {@link #tms()} resources (origins, rates, shipments, trackers, manifests,
 * handovers), the {@link #bms()} resources (accounts, payment methods) and the {@link #doc()}
 * resources (documents). The OAuth token
 * operation is handled by {@link TokenManager}.
 * {@code RequestSigner} is deliberately not surfaced (no public
 * placeholder).
 */
public final class FlowabbitClient {

    /**
     * Path prefix of every Open API operation, the token endpoint included.
     * {@code baseUrl} is only the domain the customer uses (there is no
     * default domain); request URLs are {@code baseUrl + API_PREFIX + <operation path>}.
     */
    private static final String API_PREFIX = "/api/v1";

    public static final String SDK_VERSION = "1.2.0";

    /** A download may answer with a redirect to a short-lived signed storage link. */
    private static final int MAX_REDIRECTS = 5;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final String baseUrl;
    private final Duration timeout;
    private final HttpClient http;
    private final RetryPolicy retry;
    private final TokenManager tokenManager;
    private final String userAgent;
    private final Clock clock;
    private final TmsResource tmsResource;
    private final BmsResource bmsResource;
    private final DocResource docResource;

    private FlowabbitClient(Builder b) {
        if (b.clientId == null || b.clientId.isEmpty()) {
            throw new IllegalArgumentException("clientId is required");
        }
        if (b.clientSecret == null || b.clientSecret.isEmpty()) {
            throw new IllegalArgumentException("clientSecret is required");
        }
        if (b.baseUrl == null || b.baseUrl.isEmpty()) {
            throw new IllegalArgumentException("baseUrl is required (no default placeholder)");
        }
        this.baseUrl = domainOrigin(b.baseUrl);
        this.timeout = b.timeout != null ? b.timeout : Duration.ofSeconds(30);
        this.http = b.http != null ? b.http : new JdkHttpClient(this.timeout);
        this.retry = b.retry != null ? b.retry : new RetryPolicy(b.maxRetries);
        this.clock = b.clock != null ? b.clock : new SystemClock();
        this.tokenManager = b.tokenManager != null ? b.tokenManager : new TokenManager(
                b.clientId, b.clientSecret, buildUrl("/oauth/token"), this.http, 60.0, this.clock);
        this.userAgent = buildUserAgent(b.userAgentExtra);
        this.tmsResource = new TmsResource(this);
        this.bmsResource = new BmsResource(this);
        this.docResource = new DocResource(this);
    }

    public static Builder builder() {
        return new Builder();
    }

    private static String buildUserAgent(String extra) {
        String ua = "flowabbit-sdk-java/" + SDK_VERSION;
        if (extra == null || extra.isEmpty()) {
            return ua;
        }
        return ua + " " + extra;
    }

    /**
     * {@code baseUrl} without trailing {@code /}; it must be a domain only
     * ({@code https://example.com}), because the SDK adds {@link #API_PREFIX} itself.
     */
    private static String domainOrigin(String baseUrl) {
        String origin = baseUrl;
        while (origin.endsWith("/")) {
            origin = origin.substring(0, origin.length() - 1);
        }
        URI uri = null;
        try {
            uri = new URI(origin);
        } catch (URISyntaxException ignored) {
            uri = null;
        }
        String scheme = uri == null || uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        boolean domainOnly = uri != null
                && (scheme.equals("http") || scheme.equals("https"))
                && uri.getRawAuthority() != null && !uri.getRawAuthority().isEmpty()
                && (uri.getRawPath() == null || uri.getRawPath().isEmpty())
                && uri.getRawQuery() == null
                && uri.getRawFragment() == null;
        if (!domainOnly) {
            throw new IllegalArgumentException("baseUrl must be the domain only, such as https://example.com, "
                    + "without a path (the SDK adds " + API_PREFIX + "); got " + baseUrl);
        }
        return origin;
    }

    public TmsResource tms() {
        return tmsResource;
    }

    public BmsResource bms() {
        return bmsResource;
    }

    public DocResource doc() {
        return docResource;
    }

    public TokenManager getTokenManager() {
        return tokenManager;
    }

    public RetryPolicy getRetryPolicy() {
        return retry;
    }

    /** {@code GET /me}: the client, App, customer and scopes behind the credentials. */
    public ApiResponse me() {
        return internalRequest("GET", "/me", null, false);
    }

    /**
     * Resource-level request entry point. Public because resource classes in
     * sibling packages need to call it; treat as {@code @apiNote} internal.
     *
     * @param replaySafe lets a POST be retried; set it only when a replay
     *                   cannot duplicate side effects
     */
    public ApiResponse internalRequest(String method,
                                        String path,
                                        Map<String, Object> body,
                                        boolean replaySafe) {
        return buildResponse(send(method, path, body, replaySafe, "application/json", false));
    }

    /**
     * Resource-level file download: {@code GET path} and return the body as
     * bytes, never parsed as JSON. Errors still come back as Problem Details
     * and map to the typed errors. A redirect (a short-lived signed storage
     * link in {@code Location}) is followed here without the
     * {@code Authorization} header: the access token is only ever sent to the
     * API domain. After a redirect, the headers are those of the storage
     * response. Treat as internal.
     */
    public BinaryResponse internalDownload(String path) {
        HttpResponse resp = send("GET", path, null, false, "*/*", true);
        Map<String, String> headers = resp.getHeaders();
        String contentType = header(headers, "Content-Type");
        String requestId = header(headers, "X-Request-Id");
        return new BinaryResponse(resp.getBody(), contentType == null ? "" : contentType,
                dispositionFilename(header(headers, "Content-Disposition")),
                RateLimitInfo.fromHeaders(headers), requestId == null ? "" : requestId, resp.getStatus(), resp);
    }

    /** Sends with retries and returns the 2xx response; anything else is thrown as a typed error. */
    private HttpResponse send(String method, String path, Map<String, Object> body, boolean replaySafe, String accept,
                              boolean followRedirects) {
        String methodUpper = method.toUpperCase();
        String url = buildUrl(path);
        byte[] bodyBytes = encodeJsonOrNull(body);

        int attempt = 0;
        Throwable lastException = null;

        while (true) {
            attempt++;
            AccessToken token = tokenManager.fetch();
            Map<String, String> headers = new LinkedHashMap<>();
            headers.put("Authorization", token.getTokenType() + " " + token.getValue());
            headers.put("Accept", accept);
            headers.put("User-Agent", userAgent);
            if (bodyBytes != null) {
                headers.put("Content-Type", "application/json");
            }

            HttpResponse resp = null;
            boolean networkError = false;
            boolean redirected = false;
            Integer status = null;
            try {
                resp = http.request(methodUpper, url, headers, bodyBytes, timeout);
                if (followRedirects && isRedirect(resp.getStatus())) {
                    redirected = true;
                    resp = followRedirects(resp, url);
                }
                status = resp.getStatus();
            } catch (FlowabbitNetworkError e) {
                lastException = e;
                networkError = true;
            }

            // A 401 from the storage link is not about the access token.
            if (status != null && status == 401 && attempt == 1 && !redirected) {
                tokenManager.invalidate();
                continue;
            }

            if (status != null && status >= 200 && status < 300) {
                return resp;
            }

            boolean shouldRetry = retry.shouldRetry(
                    attempt, methodUpper, replaySafe, status, networkError);
            if (!shouldRetry) {
                if (networkError) {
                    throw lastException instanceof FlowabbitNetworkError
                            ? (FlowabbitNetworkError) lastException
                            : new FlowabbitNetworkError("network error (no detail)");
                }
                Objects.requireNonNull(resp);
                throw raiseApiError(resp);
            }

            Map<String, String> respHeaders = resp != null ? resp.getHeaders() : new LinkedHashMap<>();
            double delay = retry.nextDelaySeconds(attempt, respHeaders, clock.time());
            clock.sleep(delay);
        }
    }

    private static boolean isRedirect(int status) {
        return status == 301 || status == 302 || status == 303 || status == 307 || status == 308;
    }

    /**
     * GETs each {@code Location} in turn without {@code Authorization} (at most
     * {@link #MAX_REDIRECTS} hops; a further redirect is returned as it is).
     */
    private HttpResponse followRedirects(HttpResponse resp, String from) {
        String current = from;
        for (int i = 0; i < MAX_REDIRECTS; i++) {
            String location = header(resp.getHeaders(), "Location");
            if (!isRedirect(resp.getStatus()) || location == null || location.isEmpty()) {
                return resp;
            }
            try {
                current = new URI(current).resolve(new URI(location)).toString();
            } catch (URISyntaxException | IllegalArgumentException e) {
                throw new FlowabbitNetworkError("redirect Location: " + e.getMessage(), e);
            }
            Map<String, String> headers = new LinkedHashMap<>();
            headers.put("Accept", "*/*");
            headers.put("User-Agent", userAgent);
            resp = http.request("GET", current, headers, null, timeout);
        }
        return resp;
    }

    private String buildUrl(String path) {
        if (path.startsWith("http://") || path.startsWith("https://")) {
            return path;
        }
        if (!path.startsWith("/")) {
            path = "/" + path;
        }
        return baseUrl + API_PREFIX + path;
    }

    private static byte[] encodeJsonOrNull(Map<String, Object> body) {
        if (body == null) {
            return null;
        }
        try {
            return MAPPER.writeValueAsBytes(body);
        } catch (Exception e) {
            throw new IllegalArgumentException("body cannot be encoded as JSON: " + e.getMessage(), e);
        }
    }

    private ApiResponse buildResponse(HttpResponse resp) {
        Object data = null;
        if (resp.getBody().length > 0) {
            try {
                data = MAPPER.readValue(resp.getBody(), Object.class);
            } catch (Exception ignored) {
                data = null;
            }
        }
        String requestId = header(resp.getHeaders(), "X-Request-Id");
        return new ApiResponse(data, RateLimitInfo.fromHeaders(resp.getHeaders()),
                requestId == null ? "" : requestId, resp.getStatus(), resp);
    }

    private static String header(Map<String, String> headers, String name) {
        for (Map.Entry<String, String> e : headers.entrySet()) {
            if (e.getKey() != null && e.getKey().equalsIgnoreCase(name)) {
                return e.getValue();
            }
        }
        return null;
    }

    /**
     * File name from a {@code Content-Disposition} header (RFC 6266): a UTF-8
     * {@code filename*} (RFC 8187) wins over {@code filename}; {@code null}
     * when neither is given.
     */
    static String dispositionFilename(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        String plain = null;
        String extended = null;
        for (String[] param : dispositionParams(value)) {
            if (param[0].equals("filename*")) {
                String[] parts = param[1].split("'", 3);
                extended = parts.length == 3 && parts[0].equalsIgnoreCase("utf-8") ? percentDecodeUtf8(parts[2]) : null;
            } else if (param[0].equals("filename")) {
                plain = param[1];
            }
        }
        if (extended != null && !extended.isEmpty()) {
            return extended;
        }
        return plain != null && !plain.isEmpty() ? plain : null;
    }

    /** {@code name=value} parameters after the disposition type; names lowercased, quoted values unquoted. */
    private static List<String[]> dispositionParams(String value) {
        List<String[]> out = new ArrayList<>();
        int i = value.indexOf(';');
        if (i < 0) {
            return out;
        }
        int n = value.length();
        i++;
        while (i < n) {
            while (i < n && (value.charAt(i) == ' ' || value.charAt(i) == '\t' || value.charAt(i) == ';')) {
                i++;
            }
            int start = i;
            while (i < n && value.charAt(i) != '=' && value.charAt(i) != ';') {
                i++;
            }
            String name = value.substring(start, i).trim().toLowerCase(Locale.ROOT);
            if (i >= n || value.charAt(i) == ';') {
                continue;
            }
            i++;
            while (i < n && (value.charAt(i) == ' ' || value.charAt(i) == '\t')) {
                i++;
            }
            String text;
            if (i < n && value.charAt(i) == '"') {
                i++;
                StringBuilder sb = new StringBuilder();
                while (i < n && value.charAt(i) != '"') {
                    if (value.charAt(i) == '\\' && i + 1 < n) {
                        i++;
                    }
                    sb.append(value.charAt(i));
                    i++;
                }
                text = sb.toString();
                while (i < n && value.charAt(i) != ';') {
                    i++;
                }
            } else {
                start = i;
                while (i < n && value.charAt(i) != ';') {
                    i++;
                }
                text = value.substring(start, i).trim();
            }
            if (!name.isEmpty()) {
                out.add(new String[]{name, text});
            }
        }
        return out;
    }

    /**
     * Percent-decodes {@code text} as UTF-8; {@code null} unless it is visible
     * ASCII with well-formed {@code %XX} escapes that decode to valid UTF-8.
     */
    private static String percentDecodeUtf8(String text) {
        ByteBuffer bytes = ByteBuffer.allocate(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '%') {
                if (i + 2 >= text.length()) {
                    return null;
                }
                int hi = Character.digit(text.charAt(i + 1), 16);
                int lo = Character.digit(text.charAt(i + 2), 16);
                if (hi < 0 || lo < 0) {
                    return null;
                }
                bytes.put((byte) ((hi << 4) | lo));
                i += 2;
            } else if (c <= 0x20 || c > 0x7E) {
                return null;
            } else {
                bytes.put((byte) c);
            }
        }
        bytes.flip();
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(bytes).toString();
        } catch (CharacterCodingException e) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private RuntimeException raiseApiError(HttpResponse resp) {
        Map<String, Object> body = null;
        if (resp.getBody().length > 0) {
            try {
                body = MAPPER.readValue(resp.getBody(), Map.class);
            } catch (Exception ignored) {
                body = null;
            }
        }
        // A non-JSON body is not a business response: no code or message is
        // derived from it; the raw response stays attached.
        return ErrorMapper.fromResponse(resp.getStatus(), body, resp);
    }

    public static final class Builder {
        private String clientId;
        private String clientSecret;
        private String baseUrl;
        private Duration timeout;
        private int maxRetries = 3;
        private String userAgentExtra = "";
        private HttpClient http;
        private RetryPolicy retry;
        private TokenManager tokenManager;
        private Clock clock;

        public Builder clientId(String v) {
            this.clientId = v;
            return this;
        }

        public Builder clientSecret(String v) {
            this.clientSecret = v;
            return this;
        }

        public Builder baseUrl(String v) {
            this.baseUrl = v;
            return this;
        }

        public Builder timeout(Duration v) {
            this.timeout = v;
            return this;
        }

        public Builder maxRetries(int v) {
            this.maxRetries = v;
            return this;
        }

        public Builder userAgentExtra(String v) {
            this.userAgentExtra = v == null ? "" : v;
            return this;
        }

        public Builder httpClient(HttpClient v) {
            this.http = v;
            return this;
        }

        public Builder retryPolicy(RetryPolicy v) {
            this.retry = v;
            return this;
        }

        public Builder tokenManager(TokenManager v) {
            this.tokenManager = v;
            return this;
        }

        public Builder clock(Clock v) {
            this.clock = v;
            return this;
        }

        public FlowabbitClient build() {
            return new FlowabbitClient(this);
        }
    }
}
