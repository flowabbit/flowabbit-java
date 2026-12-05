package com.flowabbit.resources.tms;

import com.flowabbit.ApiResponse;
import com.flowabbit.FlowabbitClient;
import java.util.Map;

/** TMS manifests resource: manifest requests and batches (documents: {@code client.doc().documents()}). */
public final class ManifestsResource {

    private final FlowabbitClient client;

    public ManifestsResource(FlowabbitClient client) {
        this.client = client;
    }

    /**
     * {@code POST /tms/shipments/manifest}: manifest {@code body.shipment_ids}.
     *
     * <p>The request as a whole succeeds; each shipment gets its own result
     * ({@code manifested} / {@code scheduled} with a {@code manifest_no},
     * {@code not_required}, or {@code not_eligible} with a reason). Retried on
     * network errors / 429 / 5xx: a shipment that is already manifested or
     * scheduled comes back with its existing {@code manifest_no}.
     */
    public ApiResponse request(Map<String, Object> body) {
        return client.internalRequest("POST", "/tms/shipments/manifest", body, true);
    }

    /** {@code GET /tms/manifests}, first page with the default page size. */
    public ApiResponse list() {
        return list(null);
    }

    /**
     * {@code GET /tms/manifests}. {@code query} keys: {@code status},
     * {@code manifest_no}, {@code page} (from 1), {@code page_size} (1-100).
     */
    public ApiResponse list(Map<String, ?> query) {
        return client.internalRequest("GET", Paths.withQuery("/tms/manifests", query), null, false);
    }

    /** {@code GET /tms/manifests/{manifest_no}}. */
    public ApiResponse get(String manifestNo) {
        return client.internalRequest("GET", "/tms/manifests/" + Paths.segment("manifestNo", manifestNo), null, false);
    }
}
