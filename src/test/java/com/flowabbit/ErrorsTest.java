package com.flowabbit;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.flowabbit.http.HttpResponse;
import com.flowabbit.runtime.errors.FlowabbitApiError;
import com.flowabbit.runtime.errors.FlowabbitAuthError;
import com.flowabbit.runtime.errors.FlowabbitBatchEntryError;
import com.flowabbit.runtime.errors.FlowabbitRateLimitError;
import com.flowabbit.runtime.errors.FlowabbitServerError;
import com.flowabbit.runtime.errors.FlowabbitValidationError;
import com.flowabbit.runtime.errors.ErrorMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ErrorsTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** Cross-SDK fixture src/test/resources/business_error_wire.json (the same file ships with every Flowabbit SDK). */
    static List<Arguments> businessWireCases() throws IOException {
        JsonNode cases = MAPPER.readTree(Path.of("src", "test", "resources", "business_error_wire.json").toFile());
        List<Arguments> out = new ArrayList<>();
        for (JsonNode c : cases) {
            out.add(Arguments.of(c.get("name").asText(), c));
        }
        return out;
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("businessWireCases")
    void sharedBusinessWire(String name, JsonNode c) {
        Map<String, Class<?>> kindClass = Map.of(
                "validation", FlowabbitValidationError.class,
                "auth", FlowabbitAuthError.class,
                "rate_limit", FlowabbitRateLimitError.class,
                "server", FlowabbitServerError.class,
                "base", FlowabbitApiError.class);
        Map<String, Object> body = MAPPER.convertValue(c.get("body"), new TypeReference<LinkedHashMap<String, Object>>() { });
        FlowabbitApiError err = ErrorMapper.fromResponse(c.get("status").asInt(), body, null);
        assertSame(kindClass.get(c.get("kind").asText()), err.getClass());
        assertEquals(c.get("code").asText(), err.getErrorCode());
        assertEquals(c.get("message").asText(), err.getApiMessage());
        assertEquals(c.get("request_id").asText(), err.getRequestId());
        assertEquals(c.get("status").asInt(), err.getHttpStatus());
    }

    @ParameterizedTest
    @ValueSource(strings = {"<html>PRIVATE_SQL_TRACE</html>", "", "\"PRIVATE_SQL_TRACE\"", "[\"not\",\"an\",\"object\"]"})
    void nonJsonBodyIsNotABusinessMessage(String raw) throws Exception {
        HttpResponse response = new HttpResponse(502, Map.of(), raw.getBytes(StandardCharsets.UTF_8));
        FlowabbitClient client = FlowabbitClient.builder().clientId("fixture").clientSecret("fixture")
                .baseUrl("https://api.example.test").build();
        Method method = FlowabbitClient.class.getDeclaredMethod("raiseApiError", HttpResponse.class);
        method.setAccessible(true);
        FlowabbitApiError err = (FlowabbitApiError) method.invoke(client, response);
        assertTrue(err instanceof FlowabbitServerError);
        assertEquals("unknown_error", err.getErrorCode());
        assertEquals("", err.getApiMessage());
        assertEquals("", err.getRequestId());
        assertSame(response, err.getRawResponse());
    }

    private Map<String, Object> body(String code, String message) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", code);
        m.put("detail", message);
        return m;
    }

    @Test
    void fourHundredMapsToValidationError() {
        FlowabbitApiError err = ErrorMapper.fromResponse(400, body("invalid_request", "bad"), null);
        assertTrue(err instanceof FlowabbitValidationError);
        assertEquals("invalid_request", err.getErrorCode());
        assertEquals("bad", err.getApiMessage());
        assertEquals(400, err.getHttpStatus());
    }

    @Test
    void fourHundredOneMapsToAuthError() {
        FlowabbitApiError err = ErrorMapper.fromResponse(401, body("unauthorized", "x"), null);
        assertTrue(err instanceof FlowabbitAuthError);
    }

    @Test
    void fourHundredThreeMapsToAuthError() {
        FlowabbitApiError err = ErrorMapper.fromResponse(403, body("forbidden", "x"), null);
        assertTrue(err instanceof FlowabbitAuthError);
    }

    @Test
    void fourHundredTwentyNineMapsToRateLimitError() {
        FlowabbitApiError err = ErrorMapper.fromResponse(429, body("rate_limited", "x"), null);
        assertTrue(err instanceof FlowabbitRateLimitError);
    }

    @Test
    void fiveXXMapsToServerError() {
        FlowabbitApiError err = ErrorMapper.fromResponse(503, body("upstream_unavailable", "x"), null);
        assertTrue(err instanceof FlowabbitServerError);
    }

    @Test
    void unknownStatusFallsBackToBaseApiError() {
        FlowabbitApiError err = ErrorMapper.fromResponse(200, body("weird", ""), null);
        assertSame(FlowabbitApiError.class, err.getClass());
    }

    @Test
    void missingBodyFieldsSafe() {
        FlowabbitApiError err = ErrorMapper.fromResponse(500, new LinkedHashMap<>(), null);
        assertTrue(err instanceof FlowabbitServerError);
        assertEquals("unknown_error", err.getErrorCode());
    }

    @Test
    void batchEntryErrorIsValueNotException() {
        // Value class — must not be in Exception/Throwable hierarchy.
        // Asserted via reflection because the compiler statically rejects
        // `instanceof Exception` against a final class that does not extend
        // Exception — that compile-time block IS the structural invariant
        // we wanted to test; the runtime check below makes it explicit.
        assertFalse(Exception.class.isAssignableFrom(FlowabbitBatchEntryError.class),
                "batch entry errors must NOT extend Exception");
        assertFalse(Throwable.class.isAssignableFrom(FlowabbitBatchEntryError.class),
                "batch entry errors must NOT extend Throwable");

        FlowabbitBatchEntryError entry = new FlowabbitBatchEntryError("not_found", "m", "r", 2);
        assertEquals("not_found", entry.getErrorCode());
        assertEquals("m", entry.getApiMessage());
        assertEquals("r", entry.getRequestId());
        assertEquals(2, entry.getIndex());
        assertTrue(entry.toString().contains("FlowabbitBatchEntryError"));
    }

    @Test
    void canBeThrown() {
        FlowabbitValidationError thrown = assertThrows(FlowabbitValidationError.class, () -> {
            throw ErrorMapper.fromResponse(422, body("invalid_field", "x"), null);
        });
        assertEquals("invalid_field", thrown.getErrorCode());
    }
}
