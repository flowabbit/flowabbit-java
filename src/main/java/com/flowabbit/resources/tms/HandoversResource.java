package com.flowabbit.resources.tms;

import com.flowabbit.ApiResponse;
import com.flowabbit.FlowabbitClient;
import java.util.Map;

/** TMS handovers resource: handover records and item removal (documents: {@code client.doc().documents()}). */
public final class HandoversResource {

    private final FlowabbitClient client;

    public HandoversResource(FlowabbitClient client) {
        this.client = client;
    }

    /**
     * {@code POST /tms/handovers}: hand over {@code body.shipment_ids}.
     *
     * <p>The request as a whole succeeds; each shipment gets its own result.
     * Retried on network errors / 429 / 5xx: a shipment that is already in a
     * handover record comes back as {@code already_handed_over} with that
     * record's {@code handover_no}.
     */
    public ApiResponse create(Map<String, Object> body) {
        return client.internalRequest("POST", "/tms/handovers", body, true);
    }

    /** {@code GET /tms/handovers}, first page with the default page size. */
    public ApiResponse list() {
        return list(null);
    }

    /**
     * {@code GET /tms/handovers}. {@code query} keys: {@code status},
     * {@code handover_no}, {@code page} (from 1), {@code page_size} (1-100).
     */
    public ApiResponse list(Map<String, ?> query) {
        return client.internalRequest("GET", Paths.withQuery("/tms/handovers", query), null, false);
    }

    /** {@code GET /tms/handovers/{handover_no}}. */
    public ApiResponse get(String handoverNo) {
        return client.internalRequest("GET", "/tms/handovers/" + Paths.segment("handoverNo", handoverNo), null, false);
    }

    /**
     * {@code GET /tms/handovers/by-document/{document_no}}: the records listing
     * a carrier form number, handover number or manifest number.
     */
    public ApiResponse findByDocument(String documentNo) {
        return client.internalRequest("GET",
                "/tms/handovers/by-document/" + Paths.segment("documentNo", documentNo), null, false);
    }

    /**
     * {@code POST /tms/handovers/{handover_no}/items/remove}: remove
     * {@code body.shipment_ids} from the record, with {@code body.reason}.
     *
     * <p>Never retried automatically: replaying a removal that succeeded
     * returns {@code TMS_HANDOVER_ITEM_NOT_REVOCABLE}; read the record with
     * {@link #get} before trying again.
     */
    public ApiResponse removeItems(String handoverNo, Map<String, Object> body) {
        return client.internalRequest("POST",
                "/tms/handovers/" + Paths.segment("handoverNo", handoverNo) + "/items/remove", body, false);
    }
}
