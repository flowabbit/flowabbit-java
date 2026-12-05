package com.flowabbit.http;

import com.flowabbit.runtime.errors.FlowabbitNetworkError;

import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Default {@link HttpClient} using JDK 11+ stdlib {@code java.net.http.HttpClient}.
 *
 * <p>JDK only — no OkHttp / Apache / extra HTTP deps. The
 * underlying {@code java.net.http.HttpClient} is created lazily and re-used
 * for the lifetime of this instance.
 */
public final class JdkHttpClient implements HttpClient {

    private final java.net.http.HttpClient jdk;
    private final Duration defaultTimeout;

    public JdkHttpClient() {
        this(Duration.ofSeconds(30));
    }

    public JdkHttpClient(Duration defaultTimeout) {
        this.jdk = java.net.http.HttpClient.newBuilder()
                .connectTimeout(defaultTimeout)
                .followRedirects(java.net.http.HttpClient.Redirect.NEVER)
                .build();
        this.defaultTimeout = defaultTimeout;
    }

    @Override
    public HttpResponse request(String method,
                                 String url,
                                 Map<String, String> headers,
                                 byte[] body,
                                 Duration timeout) {
        HttpRequest.BodyPublisher bp = body == null
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofByteArray(body);
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .method(method.toUpperCase(), bp)
                .timeout(timeout != null ? timeout : defaultTimeout);
        if (headers != null) {
            for (Map.Entry<String, String> e : headers.entrySet()) {
                builder.header(e.getKey(), e.getValue());
            }
        }
        try {
            java.net.http.HttpResponse<byte[]> jdkResp =
                    jdk.send(builder.build(), BodyHandlers.ofByteArray());
            return new HttpResponse(jdkResp.statusCode(), flattenHeaders(jdkResp.headers().map()), jdkResp.body());
        } catch (java.io.IOException | InterruptedException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new FlowabbitNetworkError("network error: " + e.getMessage(), e);
        }
    }

    private static Map<String, String> flattenHeaders(Map<String, List<String>> raw) {
        Map<String, String> out = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> e : raw.entrySet()) {
            if (e.getValue() == null || e.getValue().isEmpty()) {
                continue;
            }
            out.put(e.getKey(), String.join(", ", e.getValue()));
        }
        return out;
    }
}
