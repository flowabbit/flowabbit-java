package com.flowabbit;

import com.flowabbit.runtime.AccessToken;
import com.flowabbit.runtime.TokenManager;
import com.flowabbit.runtime.errors.FlowabbitOAuthError;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TokenManagerTest {

    private Map<String, Object> ok(String token, int expiresIn) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("access_token", token);
        m.put("token_type", "Bearer");
        m.put("expires_in", expiresIn);
        return m;
    }

    @Test
    void fetchCachesUntilExpiryBuffer() {
        FakeHttpClient http = new FakeHttpClient();
        FakeClock clock = new FakeClock();
        http.add("POST", "/oauth/token", 200, ok("tk", 3600));

        TokenManager mgr = new TokenManager("cid", "secret", "https://x.test/oauth/token", http, 60.0, clock);
        AccessToken t1 = mgr.fetch();
        AccessToken t2 = mgr.fetch();
        assertSame(t1, t2, "second fetch reuses cached AccessToken");
        assertEquals(1, http.calls.size());

        clock.advance(3600 - 60 - 1);
        mgr.fetch();
        assertEquals(1, http.calls.size(), "still within buffer, no re-fetch");

        clock.advance(2);
        mgr.fetch();
        assertEquals(2, http.calls.size(), "buffer crossed, re-fetch");
    }

    @Test
    void invalidateForcesRefetch() {
        FakeHttpClient http = new FakeHttpClient();
        FakeClock clock = new FakeClock();
        http.add("POST", "/oauth/token", 200, ok("tk", 3600));

        TokenManager mgr = new TokenManager("cid", "secret", "https://x.test/oauth/token", http, 60.0, clock);
        mgr.fetch();
        mgr.invalidate();
        mgr.fetch();
        assertEquals(2, http.calls.size());
    }

    @Test
    void oauthErrorResponseRaisesTypedError() {
        FakeHttpClient http = new FakeHttpClient();
        FakeClock clock = new FakeClock();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", "invalid_client");
        body.put("error_description", "bad secret");
        http.add("POST", "/oauth/token", 401, body);

        TokenManager mgr = new TokenManager("cid", "secret", "https://x.test/oauth/token", http, 60.0, clock);
        FlowabbitOAuthError exc = assertThrows(FlowabbitOAuthError.class, mgr::fetch);
        assertEquals("invalid_client", exc.getError());
        assertEquals(Integer.valueOf(401), exc.getHttpStatus());
    }

    @Test
    void emptyCredentialsRejected() {
        assertThrows(IllegalArgumentException.class, () ->
                new TokenManager("", "x", "https://x/oauth/token", new FakeHttpClient(), 60.0, new FakeClock()));
    }
}
