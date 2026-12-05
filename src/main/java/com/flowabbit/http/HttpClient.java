package com.flowabbit.http;

import com.flowabbit.runtime.errors.FlowabbitNetworkError;

import java.time.Duration;
import java.util.Map;

/**
 * Pluggable HTTP transport. Tests inject a fake; production uses
 * {@link JdkHttpClient} (stdlib {@code java.net.http.HttpClient}).
 *
 * <p>No OkHttp / Apache HTTP / extra non-JDK HTTP dependency.
 */
public interface HttpClient {

    /**
     * @throws FlowabbitNetworkError on connect/read failure
     */
    HttpResponse request(String method,
                          String url,
                          Map<String, String> headers,
                          byte[] body,
                          Duration timeout);
}
