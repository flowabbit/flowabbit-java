package com.flowabbit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.flowabbit.http.HttpClient;
import com.flowabbit.http.HttpResponse;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** In-memory HTTP fake — mirrors the Python and PHP SDKs' FakeHttpClient. */
public final class FakeHttpClient implements HttpClient {

    public static final class Call {
        public final String method;
        public final String url;
        public final Map<String, String> headers;
        public final byte[] body;

        Call(String method, String url, Map<String, String> headers, byte[] body) {
            this.method = method;
            this.url = url;
            this.headers = headers;
            this.body = body;
        }
    }

    public final List<Call> calls = new ArrayList<>();
    private final List<Route> routes = new ArrayList<>();
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final class Route {
        final String method;
        final String suffix;
        final Responder responder;

        Route(String method, String suffix, Responder r) {
            this.method = method;
            this.suffix = suffix;
            this.responder = r;
        }
    }

    @FunctionalInterface
    interface Responder {
        HttpResponse next();
    }

    public void add(String method, String urlSuffix, int status, Object body, Map<String, String> headers) {
        byte[] bytes = serialize(body);
        Map<String, String> hdr = headers != null ? new LinkedHashMap<>(headers) : Collections.emptyMap();
        HttpResponse resp = new HttpResponse(status, hdr, bytes);
        routes.add(new Route(method.toUpperCase(), urlSuffix, () -> resp));
    }

    public void add(String method, String urlSuffix, int status, Object body) {
        add(method, urlSuffix, status, body, null);
    }

    public void addSequence(String method, String urlSuffix, List<HttpResponse> responses) {
        int[] idx = new int[]{0};
        routes.add(new Route(method.toUpperCase(), urlSuffix, () -> {
            int i = idx[0];
            idx[0] = Math.min(i + 1, responses.size() - 1);
            return responses.get(i);
        }));
    }

    @Override
    public HttpResponse request(String method, String url, Map<String, String> headers, byte[] body, Duration timeout) {
        calls.add(new Call(method.toUpperCase(), url,
                headers == null ? Collections.emptyMap() : new LinkedHashMap<>(headers),
                body));
        for (Route r : routes) {
            if (r.method.equals(method.toUpperCase()) && url.endsWith(r.suffix)) {
                return r.responder.next();
            }
        }
        return new HttpResponse(404, Collections.emptyMap(), "{\"error_code\":\"route_not_mocked\"}".getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] serialize(Object body) {
        if (body == null) {
            return new byte[0];
        }
        if (body instanceof byte[]) {
            return (byte[]) body;
        }
        if (body instanceof String) {
            return ((String) body).getBytes(StandardCharsets.UTF_8);
        }
        try {
            return MAPPER.writeValueAsBytes(body);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
