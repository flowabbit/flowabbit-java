package com.flowabbit.runtime;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.flowabbit.http.HttpClient;
import com.flowabbit.http.HttpResponse;
import com.flowabbit.runtime.errors.FlowabbitOAuthError;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * OAuth2 client_credentials token manager.
 *
 * <p>client_credentials only, no
 * refresh_token, no explicit scope arg (server returns all authorized
 * scopes). In-memory cache; multi-instance clients each fetch independently
 * — distributed cache is the customer's responsibility, not the SDK's.
 */
public final class TokenManager {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final String clientId;
    private final String clientSecret;
    private final String tokenUrl;
    private final HttpClient http;
    private final double cacheLifetimeBufferSeconds;
    private final Clock clock;

    private AccessToken cached;

    public TokenManager(String clientId,
                         String clientSecret,
                         String tokenUrl,
                         HttpClient http,
                         double cacheLifetimeBufferSeconds,
                         Clock clock) {
        if (clientId == null || clientId.isEmpty() || clientSecret == null || clientSecret.isEmpty()) {
            throw new IllegalArgumentException("clientId and clientSecret are required");
        }
        if (tokenUrl == null || tokenUrl.isEmpty()) {
            throw new IllegalArgumentException("tokenUrl is required");
        }
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.tokenUrl = tokenUrl;
        this.http = Objects.requireNonNull(http, "http");
        this.cacheLifetimeBufferSeconds = cacheLifetimeBufferSeconds;
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public TokenManager(String clientId, String clientSecret, String tokenUrl, HttpClient http) {
        this(clientId, clientSecret, tokenUrl, http, 60.0, new SystemClock());
    }

    /** Return a valid access token; fetch from the server if cache is stale. */
    public AccessToken fetch() {
        double now = clock.time();
        if (cached != null && cached.getExpiresAt() - cacheLifetimeBufferSeconds > now) {
            return cached;
        }
        cached = doFetch();
        return cached;
    }

    /** Drop the cached token. Next {@link #fetch()} re-requests from the server. */
    public void invalidate() {
        cached = null;
    }

    @SuppressWarnings("unchecked")
    private AccessToken doFetch() {
        String body = "grant_type=client_credentials"
                + "&client_id=" + urlEncode(clientId)
                + "&client_secret=" + urlEncode(clientSecret);
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Content-Type", "application/x-www-form-urlencoded");
        headers.put("Accept", "application/json");

        HttpResponse resp = http.request("POST", tokenUrl, headers, body.getBytes(StandardCharsets.UTF_8), null);

        Map<String, Object> payload;
        try {
            payload = MAPPER.readValue(resp.getBody(), Map.class);
        } catch (Exception e) {
            throw new FlowabbitOAuthError(
                    "invalid_response",
                    "token endpoint returned non-JSON body: " + e.getMessage(),
                    resp.getStatus(),
                    resp);
        }
        if (payload == null) {
            throw new FlowabbitOAuthError("invalid_response", "empty body", resp.getStatus(), resp);
        }

        if (resp.getStatus() >= 400 || !payload.containsKey("access_token")) {
            String error = stringOr(payload.get("error"), "token_request_failed");
            String desc = payload.get("error_description") == null ? null : payload.get("error_description").toString();
            throw new FlowabbitOAuthError(error, desc, resp.getStatus(), payload);
        }

        double expiresIn = 3600.0;
        Object exp = payload.get("expires_in");
        if (exp instanceof Number) {
            expiresIn = ((Number) exp).doubleValue();
        } else if (exp != null) {
            try {
                expiresIn = Double.parseDouble(exp.toString());
            } catch (NumberFormatException ignored) {
                // keep default
            }
        }
        String tokenType = stringOr(payload.get("token_type"), "Bearer");
        return new AccessToken(payload.get("access_token").toString(), clock.time() + expiresIn, tokenType);
    }

    private static String urlEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String stringOr(Object value, String fallback) {
        if (value == null) {
            return fallback;
        }
        String s = value.toString();
        return s.isEmpty() ? fallback : s;
    }
}
