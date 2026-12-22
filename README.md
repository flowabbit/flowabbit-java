# Flowabbit Java SDK

The official Java SDK for the Flowabbit logistics Open API: OAuth token
handling, safe automatic retries, typed errors, rate-limit metadata and
webhook signature verification. Uses the JDK HTTP client; the only runtime
dependency is Jackson (`jackson-databind`).

## Requirements

- Java 11 or later

## Installation

Maven:

```xml
<dependency>
    <groupId>com.flowabbit</groupId>
    <artifactId>flowabbit-java</artifactId>
    <version>1.2.0</version>
</dependency>
```

Gradle (Kotlin DSL):

```kotlin
implementation("com.flowabbit:flowabbit-java:1.2.0")
```

Gradle (Groovy DSL):

```groovy
implementation 'com.flowabbit:flowabbit-java:1.2.0'
```

## Quickstart

Create a shipment. Every value that identifies your account comes from the
environment; never hard-code credentials in source, logs or URLs.

| Environment variable | Description |
| --- | --- |
| `FLOWABBIT_BASE_URL` | Your API domain only, without a path, e.g. `https://<your-domain>` |
| `FLOWABBIT_CLIENT_ID` | OAuth client id |
| `FLOWABBIT_CLIENT_SECRET` | OAuth client secret; keep it on your server only |
| `FLOWABBIT_RATE_ID` | A `rate_id` returned by the rates operation (quote first, with the same addresses and packages) |

```java
import com.flowabbit.ApiResponse;
import com.flowabbit.FlowabbitClient;
import com.flowabbit.runtime.errors.FlowabbitApiError;

import java.util.List;
import java.util.Map;

public class Quickstart {
    public static void main(String[] args) {
        FlowabbitClient client = FlowabbitClient.builder()
                .clientId(System.getenv("FLOWABBIT_CLIENT_ID"))
                .clientSecret(System.getenv("FLOWABBIT_CLIENT_SECRET"))
                // Required, no default: your domain only, e.g. https://<your-domain> (no path; the SDK adds the API path prefix)
                .baseUrl(System.getenv("FLOWABBIT_BASE_URL"))
                .build();

        Map<String, Object> shipment = Map.of(
                // rate id returned by the rates operation
                "selected_rate_id", System.getenv("FLOWABBIT_RATE_ID"),
                "reference_no", "ORDER-1001",
                "from_address", Map.of(
                        "name", "Example Warehouse", "street1", "100 Example Road",
                        "city", "Los Angeles", "subdivision", "CA", "postal_code", "90001", "country", "US"),
                "to_address", Map.of(
                        "name", "Example Recipient", "street1", "1 Sample Street",
                        "city", "Seattle", "subdivision", "WA", "postal_code", "98101", "country", "US",
                        "is_residential", true),
                "packages", List.of(Map.of("weight", "1.2", "weight_unit", "kg")));
        Map<String, Object> request = Map.of(
                "shipments", List.of(shipment));

        try {
            // The SDK obtains and refreshes the access token. Because the entry carries a reference_no,
            // the SDK may retry a network failure: a retry that finds the shipment already created reports
            // SHIPMENT_REFERENCE_EXISTS with the existing shipment_id.
            ApiResponse response = client.tms().shipments().create(request);
            System.out.println("request id: " + response.getRequestId());
            System.out.println("result: " + response.getData());
        } catch (FlowabbitApiError e) {
            System.err.println("request failed: " + e.getErrorCode() + ": " + e.getApiMessage() + " (request id " + e.getRequestId() + ")");
            System.exit(1);
        }
    }
}
```

### Base URL and credentials

OAuth credentials (client ID / client secret) are created in the Flowabbit
customer portal (project settings → OAuth clients). Every call acts as the
customer the credentials belong to, so requests never carry `customer_id`.

`baseUrl` is required and has **no default**: it is the domain you call the
API on (the domain you read the API documentation from), scheme and host
only, such as `https://<your-domain>`. The SDK sends the token request to
`<baseUrl>/api/v1/oauth/token` and every operation to `<baseUrl>/api/v1/...`.
A value with a path (for example `https://<your-domain>/api/v1`) is
rejected when the client is built.

## Verifying webhooks

Deliveries follow the [Standard Webhooks](https://www.standardwebhooks.com)
specification. `WebhookVerifier` checks the signature headers, the signature
(constant-time, multiple signatures for secret rotation) and the delivery
time (±5 minutes), and returns the event.

```java
import com.flowabbit.runtime.WebhookEvent;
import com.flowabbit.runtime.WebhookVerifier;
import com.flowabbit.runtime.errors.FlowabbitWebhookDuplicateEventError;
import com.flowabbit.runtime.errors.FlowabbitWebhookSignatureError;

// secret: the endpoint's signing secret (whsec_...).
WebhookVerifier verifier = new WebhookVerifier(secret);

try {
    // headers: request headers (lookup is case-insensitive);
    // rawBody: the exact bytes received, before any JSON parsing.
    WebhookEvent event = verifier.verify(headers, rawBody);
    // Deduplicate on event.getEventId(), then process event.getEventType() / event.getPayload().
} catch (FlowabbitWebhookDuplicateEventError e) {
    // Only thrown when you pass a dedup hook: already processed — respond 2xx.
} catch (FlowabbitWebhookSignatureError e) {
    // Not authentic — respond 4xx and do not process.
}
```

Handling a delivery:

1. Keep the endpoint's signing secret (`whsec_...`) on your server only.
2. Verify the **raw request body bytes**, before any JSON parsing.
3. If verification fails, respond with a 4xx and do not process the event.
4. Deduplicate on the event id (`webhook-id`): it is the same for every retry
   of an event, so respond 2xx to events you have already processed.
5. Respond 2xx quickly and move slow work to a background job.

## Reference

### Operations

Request bodies are `Map<String, Object>`, list filters a `Map<String, ?>` of
query parameters (`status`, `manifest_no` / `handover_no`, `page`,
`page_size`; null values are left out; `list()` without arguments returns
the first page). Downloads return a `BinaryResponse`: `getContent()` (bytes,
never parsed as JSON), `getContentType()`, `getFilename()` (from
`Content-Disposition`, null when the server sends none), `getRateLimit()`,
`getRequestId()`. Every other method returns an `ApiResponse`. Path
parameters are percent-encoded; an empty value, `.` or `..` throws
`IllegalArgumentException` before any request.

Automatic retries (network error, 429, 5xx) follow the last column; the OAuth token operation is handled by `TokenManager`.

| Operation | HTTP | Method | Retried |
| --- | --- | --- | --- |
| `get_me` | `GET /me` | `client.me()` | yes |
| `list_origins` | `GET /tms/origins` | `client.tms().origins().list()` | yes |
| `list_payment_methods` | `GET /bms/payment-methods` | `client.bms().paymentMethods().list()` | yes |
| `list_rates` | `POST /tms/rates` | `client.tms().rates().list(body)` | yes (a quote charges nothing) |
| `create_shipments` | `POST /tms/shipments` | `client.tms().shipments().create(body)` | only when every entry has a `reference_no` |
| `modify_shipment` | `POST /tms/shipments/modify` | `client.tms().shipments().modify(body)` | never |
| `query_shipments` | `POST /tms/shipments/query` | `client.tms().shipments().query(body)` | yes (read-only) |
| `get_shipment` | `GET /tms/shipments/{id}` | `client.tms().shipments().get(shipmentId)` | yes |
| `cancel_shipment` | `POST /tms/shipments/{id}/cancel` | `client.tms().shipments().cancel(shipmentId)` | yes (a repeated cancel returns the current status) |
| `split_shipment` | `POST /tms/shipments/{id}/split` | `client.tms().shipments().split(shipmentId, body)` | never (a repeated split returns `SHIPMENT_SPLIT_ALREADY`) |
| `query_trackers` | `POST /tms/trackers/query` | `client.tms().trackers().query(body)` | yes (read-only) |
| `request_manifest` | `POST /tms/shipments/manifest` | `client.tms().manifests().request(body)` | yes (a manifested or scheduled shipment returns its `manifest_no` again) |
| `list_manifests` | `GET /tms/manifests` | `client.tms().manifests().list(query)` | yes |
| `get_manifest` | `GET /tms/manifests/{manifest_no}` | `client.tms().manifests().get(manifestNo)` | yes |
| `create_handovers` | `POST /tms/handovers` | `client.tms().handovers().create(body)` | yes (a handed-over shipment returns `already_handed_over` with its `handover_no`) |
| `list_handovers` | `GET /tms/handovers` | `client.tms().handovers().list(query)` | yes |
| `get_handover` | `GET /tms/handovers/{handover_no}` | `client.tms().handovers().get(handoverNo)` | yes |
| `find_handovers_by_document` | `GET /tms/handovers/by-document/{document_no}` | `client.tms().handovers().findByDocument(documentNo)` | yes |
| `remove_handover_items` | `POST /tms/handovers/{handover_no}/items/remove` | `client.tms().handovers().removeItems(handoverNo, body)` | never |
| `list_documents` | `GET /doc/documents` | `client.doc().documents().list(refType, ref)` | yes |
| `get_document` | `GET /doc/documents/{id}` | `client.doc().documents().get(documentId)` | yes |
| `download_document` | `GET /doc/documents/{id}/file` | `client.doc().documents().download(documentId)` | yes |
| `merge_documents` | `GET /doc/documents/merged` | `client.doc().documents().merged(refType, ref[, options])` | yes |
| `list_document_types` | `GET /doc/document-types` | `client.doc().documents().types()` | yes |

### Documents

Labels, customs documents, proof of delivery, carrier manifest forms and
handover sheets are documents of a parent record: `refType` is `waybill`
(`ref` = shipment ID `shp_…`), `manifest` (manifest batch number) or
`handover` (handover number). `list` returns each document with its
`download_path`; `download` returns one file; `merged` returns one PDF that
merges documents page by page.

`merged` sends its parameters as given (the SDK does not filter or reorder):
without `documentIds` the server merges the active carrier-side documents
(`sources` defaults to `carrier`; pass `sources(List.of("carrier", "customer"))`
to add the documents you uploaded) in its default order; `documentIds` (at
most 50, no duplicates) is merged in the given order and makes the server
ignore `types`, `sources` and `printMedia`.

```java
BinaryResponse pdf = client.doc().documents().merged("waybill", "shp_...",
        new MergedDocumentsOptions().documentIds(List.of("doc_...", "doc_...")));
BinaryResponse customs = client.doc().documents().merged("waybill", "shp_...",
        new MergedDocumentsOptions()
                .types(List.of("customs_declaration", "commercial_invoice"))
                .sources(List.of("carrier", "customer")));
```

A stored file answers `302` with a short-lived signed link; the SDK follows
it without the `Authorization` header (the access token is only sent to your
API domain). The default transport never follows redirects on its own.

### `reference_no` and safe retries

Every shipment entry needs a `reference_no` (non-blank, at most 100
characters). It is unique per customer among shipments that are not
cancelled or voided, compared case-insensitively. A second entry with the
same reference fails with `SHIPMENT_REFERENCE_EXISTS`; when an existing
shipment holds the reference, the entry also carries that shipment's
`shipment_id` (not for two duplicate entries in the same batch). Cancelling or voiding a
shipment frees its reference.

That makes `create` safe to retry after a network failure: if the
first attempt reached the server, the retry reports
`SHIPMENT_REFERENCE_EXISTS` with the existing `shipment_id`. Treat that as
"already created" when the `shipment_id` is the one you expect.
`SHIPMENT_BATCH_ROLLED_BACK` means the entry was not created because another
entry in the batch hit a concurrent conflict; retry it unchanged.

### `ApiResponse.getData()` typing

`getData()` returns the **raw parsed JSON body** typed as `Object` —
either a `Map<String, Object>` (object response), a `List<Object>` (array),
or `null` (204 / empty body). The SDK does not map responses to typed model classes.

### Webhook duplicate vs signature failure

```java
try {
    WebhookEvent event = verifier.verify(headers, rawBody);
    // ... process event
} catch (FlowabbitWebhookDuplicateEventError e) {
    // Normal idempotent dedup — ACK 200, no alert.
    log.info("duplicate webhook ignored: {}", e.getEventId());
} catch (FlowabbitWebhookSignatureError e) {
    // Real auth failure — reject + alert.
    log.warn("webhook signature invalid: {}", e.getMessage());
}
```

The two exceptions are **siblings**, not parent/child — a single catch
clause cannot accidentally collapse them.

`event_type` is read from the signed JSON body (`event_type` field); the
`X-Flowabbit-Event` header carries the same value for routing before
verification and is not trusted on its own. Event types are an open set
(for example `manifest.completed`): handle the ones you know and acknowledge
the rest.

### `RetryPolicy.maxRetries`

`maxRetries=N` produces **N+1 total attempts** (1 initial + N retries).
Default is `maxRetries=3`. Network errors, 429 and 5xx are retried for
`GET`, `HEAD`, `DELETE` and `OPTIONS`, and for the `POST` operations whose
replay cannot repeat an effect (see the Retried column under Operations).
`POST /tms/shipments` is retried only when every entry carries a non-blank
`reference_no`; modify, split and handover item removal are never retried.

### Runtime helpers (under `com.flowabbit.runtime`)

| Helper                | Purpose                                                                  |
| --------------------- | ------------------------------------------------------------------------ |
| `TokenManager`        | OAuth2 client_credentials, lazy fetch, 60s expiry buffer, 401 refresh    |
| `RetryPolicy`         | Replay-safe retries only, RFC 9333 Reset > Retry-After > exponential backoff |
| `errors.ErrorMapper`  | Maps `(httpStatus, Problem Details body)` → typed `FlowabbitApiError`; `getErrorCode()` / `getApiMessage()` / `getRequestId()` come from `code` / `detail` / `request_id` (missing → `unknown_error` / empty) |
| `WebhookVerifier`     | Standard Webhooks (`webhook-id` / `webhook-timestamp` / `webhook-signature`, `whsec_` secrets, multi-signature rotation), ±5 min skew, customer-supplied `Predicate<String>` dedup hook |
| `RateLimitInfo`       | RFC 9333 `RateLimit-*` + legacy `X-RateLimit-*` parsed off responses     |

### Default HTTP transport

`JdkHttpClient` (default) wraps `java.net.http.HttpClient` from the JDK 11+
standard library. **No OkHttp / Apache HttpClient dependency.**

### Not included

- Async / reactive / streaming variants.
- Multi-tenant token pool / distributed cache.
- Webhook `event_id` deduplication storage (caller supplies the hook).
- Retry of `POST /tms/shipments` when any entry lacks `reference_no`.

## Versioning and releases

Versions follow [Semantic Versioning](https://semver.org). Pushing a
`vX.Y.Z` tag runs the release workflow, which checks that the tag matches
the `pom.xml` version, then builds, signs and publishes the jar, sources
jar and javadoc jar to [Maven Central](https://central.sonatype.com/artifact/com.flowabbit/flowabbit-java).
See [CHANGELOG.md](CHANGELOG.md).

## Support

Open an issue in this repository:
https://github.com/flowabbit/flowabbit-java/issues

## Development

```bash
mvn verify
```

## License

Apache License, Version 2.0. See [LICENSE](LICENSE).
