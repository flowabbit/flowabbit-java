package com.flowabbit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.flowabbit.http.HttpResponse;
import com.flowabbit.resources.doc.MergedDocumentsOptions;
import com.flowabbit.resources.tms.HandoversResource;
import com.flowabbit.resources.tms.ManifestsResource;
import com.flowabbit.resources.tms.ShipmentsResource;
import com.flowabbit.runtime.errors.FlowabbitServerError;
import com.flowabbit.runtime.errors.FlowabbitValidationError;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every Open API operation exposed by FlowabbitClient, against the fake HTTP
 * client: method, URL (path + query), body, headers, retry rule, binary
 * downloads and error mapping. Mirrors Python tests/test_tms_operations.py.
 */
class TmsOperationsTest {

    private static final String BASE = "https://api.example.test/api/v1";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** name, call, method, path with query, body sent, retried on 5xx. */
    static Stream<Arguments> jsonOperations() {
        Map<String, Object> ids = mapOf("shipment_ids", Arrays.asList("shp_1", "shp_2"));
        Map<String, Object> remove = mapOf("shipment_ids", Collections.singletonList("shp_1"), "reason", "not_handed");
        Map<String, Object> split = mapOf("groups", Arrays.asList(Collections.singletonList(1), Arrays.asList(2, 3)),
                "reference_nos", Arrays.asList("R1-A", "R1-B"));
        Map<String, Object> savedPayment = mapOf("method", "saved_payment_method", "saved_payment_method_id", "spm_1");
        Map<String, Object> createPaid = mapOf("shipments", Collections.singletonList(mapOf("reference_no", "R1")),
                "payment", savedPayment);
        Map<String, Object> splitPaid = mapOf("groups", Arrays.asList(Collections.singletonList(1), Collections.singletonList(2)),
                "payment", savedPayment);
        Map<String, Object> rates = mapOf("requests", Collections.singletonList(mapOf("x", 1)));
        Map<String, Object> query = mapOf("reference_nos", Collections.singletonList("R1"));
        Map<String, Object> trackers = mapOf("tracking_nos", Collections.singletonList("T1"));
        Map<String, Object> listQuery = new LinkedHashMap<>();
        listQuery.put("status", "completed");
        listQuery.put("page", 2);
        listQuery.put("page_size", 50);
        listQuery.put("handover_no", null);
        return Stream.of(
                op("get_me", c -> c.me(), "GET", "/me", null, true),
                op("list_origins", c -> c.tms().origins().list(), "GET", "/tms/origins", null, true),
                op("list_accounts", c -> c.bms().accounts().list(), "GET", "/bms/accounts", null, true),
                op("list_accounts_by_currency", c -> c.bms().accounts().list("USD"), "GET", "/bms/accounts?currency=USD", null, true),
                op("list_payment_methods", c -> c.bms().paymentMethods().list(), "GET", "/bms/payment-methods", null, true),
                op("list_rates", c -> c.tms().rates().list(rates), "POST", "/tms/rates", rates, true),
                op("query_shipments", c -> c.tms().shipments().query(query), "POST", "/tms/shipments/query", query, true),
                op("get_shipment", c -> c.tms().shipments().get("shp_1"), "GET", "/tms/shipments/shp_1", null, true),
                op("cancel_shipment", c -> c.tms().shipments().cancel("shp_1"), "POST", "/tms/shipments/shp_1/cancel", null, true),
                op("split_shipment", c -> c.tms().shipments().split("shp_1", split), "POST", "/tms/shipments/shp_1/split", split, false),
                op("split_shipment_with_payment", c -> c.tms().shipments().split("shp_1", splitPaid), "POST", "/tms/shipments/shp_1/split", splitPaid, false),
                op("create_shipments_with_payment", c -> c.tms().shipments().create(createPaid), "POST", "/tms/shipments", createPaid, true),
                op("query_trackers", c -> c.tms().trackers().query(trackers), "POST", "/tms/trackers/query", trackers, true),
                op("request_manifest", c -> c.tms().manifests().request(ids), "POST", "/tms/shipments/manifest", ids, true),
                op("list_manifests", c -> c.tms().manifests().list(), "GET", "/tms/manifests", null, true),
                op("get_manifest", c -> c.tms().manifests().get("M001"), "GET", "/tms/manifests/M001", null, true),
                op("create_handovers", c -> c.tms().handovers().create(ids), "POST", "/tms/handovers", ids, true),
                op("list_handovers", c -> c.tms().handovers().list(listQuery), "GET",
                        "/tms/handovers?page=2&page_size=50&status=completed", null, true),
                op("get_handover", c -> c.tms().handovers().get("H001"), "GET", "/tms/handovers/H001", null, true),
                op("find_handovers_by_document", c -> c.tms().handovers().findByDocument("F-9"), "GET",
                        "/tms/handovers/by-document/F-9", null, true),
                op("list_documents", c -> c.doc().documents().list("waybill", "shp_1"), "GET",
                        "/doc/documents?ref=shp_1&ref_type=waybill", null, true),
                op("get_document", c -> c.doc().documents().get("doc_1"), "GET", "/doc/documents/doc_1", null, true),
                op("list_document_types", c -> c.doc().documents().types(), "GET", "/doc/document-types", null, true),
                op("remove_handover_items", c -> c.tms().handovers().removeItems("H001", remove), "POST",
                        "/tms/handovers/H001/items/remove", remove, false));
    }

    /** name, call, path. */
    static Stream<Arguments> downloads() {
        return Stream.of(
                Arguments.of("download_document",
                        (Function<FlowabbitClient, BinaryResponse>) c -> c.doc().documents().download("doc_1"),
                        "/doc/documents/doc_1/file"),
                Arguments.of("merge_documents",
                        (Function<FlowabbitClient, BinaryResponse>) c -> c.doc().documents().merged("waybill", "shp_1"),
                        "/doc/documents/merged?ref=shp_1&ref_type=waybill"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("jsonOperations")
    void jsonOperationRequestAndResponse(String name, Function<FlowabbitClient, ApiResponse> call, String method,
                                         String path, Map<String, Object> body, boolean retried) throws Exception {
        FakeHttpClient http = new FakeHttpClient();
        FlowabbitClient client = client(http);
        http.add(method, path, 200, mapOf("success", true, "data", mapOf("op", name)),
                Collections.singletonMap("X-Request-Id", "req_1"));

        ApiResponse res = call.apply(client);

        assertEquals(200, res.getHttpStatus());
        assertEquals(mapOf("success", true, "data", mapOf("op", name)), res.getData());
        assertEquals("req_1", res.getRequestId());
        List<FakeHttpClient.Call> calls = businessCalls(http);
        assertEquals(1, calls.size());
        assertEquals(method, calls.get(0).method);
        assertEquals(BASE + path, calls.get(0).url);
        assertEquals("Bearer tk", calls.get(0).headers.get("Authorization"));
        assertEquals("application/json", calls.get(0).headers.get("Accept"));
        assertFalse(calls.get(0).headers.containsKey("Idempotency-Key"));
        if (body == null) {
            assertNull(calls.get(0).body);
            assertFalse(calls.get(0).headers.containsKey("Content-Type"));
        } else {
            assertEquals(body, MAPPER.readValue(calls.get(0).body, Map.class));
            assertEquals("application/json", calls.get(0).headers.get("Content-Type"));
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("jsonOperations")
    void jsonOperationRetryRule(String name, Function<FlowabbitClient, ApiResponse> call, String method,
                                String path, Map<String, Object> body, boolean retried) {
        FakeHttpClient http = new FakeHttpClient();
        FlowabbitClient client = client(http);
        http.addSequence(method, path, Arrays.asList(
                new HttpResponse(503, Collections.singletonMap("Retry-After", "0"),
                        "{\"code\":\"OAUTH_SERVICE_UNAVAILABLE\"}".getBytes(StandardCharsets.UTF_8)),
                new HttpResponse(200, Collections.emptyMap(), "{\"success\":true}".getBytes(StandardCharsets.UTF_8))));

        if (retried) {
            assertEquals(mapOf("success", true), call.apply(client).getData());
            assertEquals(2, businessCalls(http).size());
        } else {
            FlowabbitServerError e = assertThrows(FlowabbitServerError.class, () -> call.apply(client));
            assertEquals("OAUTH_SERVICE_UNAVAILABLE", e.getErrorCode());
            assertEquals(1, businessCalls(http).size(), name + " must not be retried automatically");
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("downloads")
    void downloadReturnsBytesAndContentType(String name, Function<FlowabbitClient, BinaryResponse> call, String path) {
        FakeHttpClient http = new FakeHttpClient();
        FlowabbitClient client = client(http);
        byte[] payload = new byte[]{'%', 'P', 'D', 'F', '\n', (byte) 0xFF, (byte) 0xFE, 0, 'b'};
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Content-Type", "application/pdf");
        headers.put("Content-Disposition", "attachment; filename=\"x.pdf\"; filename*=UTF-8''na%C3%AFve.pdf");
        headers.put("X-Request-Id", "req_dl");
        headers.put("RateLimit-Remaining", "9");
        http.add("GET", path, 200, payload, headers);

        BinaryResponse res = call.apply(client);

        assertArrayEquals(payload, res.getContent());
        assertEquals("application/pdf", res.getContentType());
        assertEquals("naïve.pdf", res.getFilename());
        assertEquals("req_dl", res.getRequestId());
        assertEquals(9, res.getRateLimit().getRemaining());
        List<FakeHttpClient.Call> calls = businessCalls(http);
        assertEquals(1, calls.size());
        assertEquals("GET", calls.get(0).method);
        assertEquals(BASE + path, calls.get(0).url);
        assertEquals("*/*", calls.get(0).headers.get("Accept"));
        assertNull(calls.get(0).body);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("downloads")
    void downloadErrorMapsProblemDetails(String name, Function<FlowabbitClient, BinaryResponse> call, String path) {
        FakeHttpClient http = new FakeHttpClient();
        FlowabbitClient client = client(http);
        http.add("GET", path, 409, mapOf("type", "about:blank", "status", 409, "code", "TMS_LABEL_NOT_READY",
                "detail", "not ready", "request_id", "req_409"),
                Collections.singletonMap("Content-Type", "application/problem+json"));

        FlowabbitValidationError e = assertThrows(FlowabbitValidationError.class, () -> call.apply(client));

        assertEquals("TMS_LABEL_NOT_READY", e.getErrorCode());
        assertEquals("not ready", e.getApiMessage());
        assertEquals("req_409", e.getRequestId());
        assertEquals(1, businessCalls(http).size());
    }

    @Test
    void downloadWithoutDispositionHasNoFilename() {
        FakeHttpClient http = new FakeHttpClient();
        FlowabbitClient client = client(http);
        http.add("GET", "/doc/documents/doc_1/file", 200, "^XA^XZ",
                Collections.singletonMap("Content-Type", "application/octet-stream"));

        BinaryResponse res = client.doc().documents().download("doc_1");

        assertArrayEquals("^XA^XZ".getBytes(StandardCharsets.UTF_8), res.getContent());
        assertEquals("application/octet-stream", res.getContentType());
        assertNull(res.getFilename());
    }

    @Test
    void downloadIsRetriedLikeAGet() {
        FakeHttpClient http = new FakeHttpClient();
        FlowabbitClient client = client(http);
        http.addSequence("GET", "/doc/documents/doc_1/file", Arrays.asList(
                new HttpResponse(502, Collections.singletonMap("Retry-After", "0"), new byte[0]),
                new HttpResponse(200, Collections.singletonMap("Content-Type", "application/pdf"),
                        "%PDF".getBytes(StandardCharsets.UTF_8))));

        assertArrayEquals("%PDF".getBytes(StandardCharsets.UTF_8),
                client.doc().documents().download("doc_1").getContent());
        assertEquals(2, businessCalls(http).size());
    }

    @Test
    void pathParametersArePercentEncoded() {
        FakeHttpClient http = new FakeHttpClient();
        FlowabbitClient client = client(http);
        String encoded = "/tms/handovers/by-document/A%2FB%20%3F%23%C3%A4~";
        http.add("GET", encoded, 200, mapOf("ok", true));

        client.tms().handovers().findByDocument("A/B ?#ä~");

        assertEquals(BASE + encoded, businessCalls(http).get(0).url);
    }

    @Test
    void queryValuesAreSortedAndPercentEncoded() {
        FakeHttpClient http = new FakeHttpClient();
        FlowabbitClient client = client(http);
        String path = "/tms/manifests?manifest_no=M%2F1%26x%3D&page=1&status=partial%20failed";
        http.add("GET", path, 200, mapOf("ok", true));

        client.tms().manifests().list(mapOf("status", "partial failed", "page", 1, "manifest_no", "M/1&x="));

        assertEquals(BASE + path, businessCalls(http).get(0).url);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", ".", ".."})
    void invalidPathParameterRejectedBeforeAnyRequest(String bad) {
        FakeHttpClient http = new FakeHttpClient();
        FlowabbitClient client = client(http);

        IllegalArgumentException a = assertThrows(IllegalArgumentException.class,
                () -> client.tms().shipments().cancel(bad));
        IllegalArgumentException b = assertThrows(IllegalArgumentException.class,
                () -> client.doc().documents().download(bad));

        assertTrue(a.getMessage().contains("shipmentId"));
        assertTrue(b.getMessage().contains("documentId"));
        assertTrue(http.calls.isEmpty());
    }

    @Test
    void documentsMergedPassesEveryParameterThrough() {
        FakeHttpClient http = new FakeHttpClient();
        FlowabbitClient client = client(http);
        String path = "/doc/documents/merged?document_ids=doc_c%2Cdoc_a&print_media=a4&ref=shp_1&ref_type=waybill"
                + "&sources=carrier%2Ccustomer&types=customs_declaration%2Ccommercial_invoice";
        http.add("GET", path, 200, "%PDF", Collections.singletonMap("Content-Type", "application/pdf"));

        BinaryResponse res = client.doc().documents().merged("waybill", "shp_1", new MergedDocumentsOptions()
                .types(Arrays.asList("customs_declaration", "commercial_invoice"))
                .sources(Arrays.asList("carrier", "customer"))
                .printMedia("a4")
                .documentIds(Arrays.asList("doc_c", "doc_a")));

        assertArrayEquals("%PDF".getBytes(StandardCharsets.UTF_8), res.getContent());
        List<FakeHttpClient.Call> calls = businessCalls(http);
        assertEquals(1, calls.size());
        assertEquals(BASE + path, calls.get(0).url);
    }

    @Test
    void downloadFollowsRedirectWithoutAuthorization() {
        FakeHttpClient http = new FakeHttpClient();
        FlowabbitClient client = client(http);
        String signed = "https://files.example.test/apps/1/doc_1.pdf?sig=abc";
        http.add("GET", "/doc/documents/doc_1/file", 302, null, Collections.singletonMap("Location", signed));
        http.add("GET", "/apps/1/doc_1.pdf?sig=abc", 200, "%PDF-1.7", Collections.singletonMap("Content-Type", "application/pdf"));

        BinaryResponse res = client.doc().documents().download("doc_1");

        assertEquals(200, res.getHttpStatus());
        assertArrayEquals("%PDF-1.7".getBytes(StandardCharsets.UTF_8), res.getContent());
        assertEquals("application/pdf", res.getContentType());
        List<FakeHttpClient.Call> calls = businessCalls(http);
        assertEquals(2, calls.size());
        assertEquals(BASE + "/doc/documents/doc_1/file", calls.get(0).url);
        assertEquals("Bearer tk", calls.get(0).headers.get("Authorization"));
        assertEquals("GET", calls.get(1).method);
        assertEquals(signed, calls.get(1).url);
        assertFalse(calls.get(1).headers.containsKey("Authorization"));
        assertNull(calls.get(1).body);
    }

    @Test
    void retiredDownloadMethodsAreGone() {
        for (Method m : ShipmentsResource.class.getMethods()) {
            assertFalse(m.getName().equals("label"), "ShipmentsResource.label must be retired");
        }
        for (Class<?> c : Arrays.<Class<?>>asList(ManifestsResource.class, HandoversResource.class)) {
            for (Method m : c.getMethods()) {
                assertFalse(m.getName().equals("downloadDocument"), c.getSimpleName() + ".downloadDocument must be retired");
            }
        }
    }

    private static Arguments op(String name, Function<FlowabbitClient, ApiResponse> call, String method, String path,
                                Map<String, Object> body, boolean retried) {
        return Arguments.of(name, call, method, path, body, retried);
    }

    private static FlowabbitClient client(FakeHttpClient http) {
        http.add("POST", "/oauth/token", 200, mapOf("access_token", "tk", "token_type", "Bearer", "expires_in", 3600));
        return FlowabbitClient.builder()
                .clientId("cid")
                .clientSecret("secret")
                .baseUrl("https://api.example.test")
                .httpClient(http)
                .clock(new FakeClock())
                .build();
    }

    private static List<FakeHttpClient.Call> businessCalls(FakeHttpClient http) {
        List<FakeHttpClient.Call> out = new ArrayList<>();
        for (FakeHttpClient.Call c : http.calls) {
            if (!c.url.endsWith("/oauth/token")) {
                out.add(c);
            }
        }
        return out;
    }

    private static Map<String, Object> mapOf(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], kv[i + 1]);
        }
        return m;
    }
}
