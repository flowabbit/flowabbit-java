package com.flowabbit.resources.tms;

import com.flowabbit.ApiResponse;
import com.flowabbit.FlowabbitClient;

import java.util.List;
import java.util.Map;

/** TMS shipments resource: create, modify, query, get and cancel (labels: {@code client.doc().documents()}). */
public final class ShipmentsResource {

    private final FlowabbitClient client;

    public ShipmentsResource(FlowabbitClient client) {
        this.client = client;
    }

    /**
     * {@code POST /tms/shipments}.
     *
     * <p>Every entry in {@code body.shipments} must carry {@code reference_no}
     * (your own order number). The customer is taken from the OAuth token; do
     * not send {@code customer_id}.
     *
     * <p>Retries on network errors / 429 / 5xx happen only when every entry
     * has a non-blank {@code reference_no}. A replayed entry that the server
     * already created comes back as {@code SHIPMENT_REFERENCE_EXISTS} with the
     * existing {@code shipment_id}; treat it as "already created" when that id
     * is the one you expect.
     *
     * @param body request body, encoded as JSON by the wrapper
     */
    public ApiResponse create(Map<String, Object> body) {
        return client.internalRequest("POST", "/tms/shipments", body, allEntriesHaveReferenceNo(body));
    }

    /**
     * {@code POST /tms/shipments/modify}: replace a shipment that has no label
     * yet, located by its {@code reference_no}; {@code body} is one create entry
     * with a new {@code selected_rate_id}. The old charge is refunded and the
     * new quote charged. A shipment that already has a label returns
     * {@code SHIPMENT_HAS_LABEL} (cancel it, then create it again with the
     * same {@code reference_no}).
     *
     * <p>Never retried automatically: a lost response may hide a modify that
     * succeeded, and its quote is single-use; re-quote or read the shipment
     * before trying again.
     *
     * @param body request body, encoded as JSON by the wrapper
     */
    public ApiResponse modify(Map<String, Object> body) {
        return client.internalRequest("POST", "/tms/shipments/modify", body, false);
    }

    /**
     * {@code POST /tms/shipments/query}: look shipments up by
     * {@code shipment_ids} or {@code reference_nos}. Read-only, so it is
     * retried like a GET.
     */
    public ApiResponse query(Map<String, Object> body) {
        return client.internalRequest("POST", "/tms/shipments/query", body, true);
    }

    /** {@code GET /tms/shipments/{id}}. */
    public ApiResponse get(String shipmentId) {
        return client.internalRequest("GET", "/tms/shipments/" + Paths.segment("shipmentId", shipmentId), null, false);
    }

    /**
     * {@code POST /tms/shipments/{id}/cancel}.
     *
     * <p>Retried on network errors / 429 / 5xx: cancelling a shipment that is
     * already cancelled, voided or being cancelled returns its current status
     * instead of acting again.
     */
    public ApiResponse cancel(String shipmentId) {
        return client.internalRequest("POST",
                "/tms/shipments/" + Paths.segment("shipmentId", shipmentId) + "/cancel", null, true);
    }

    /**
     * {@code true} when {@code body.shipments} is a non-empty list and every
     * entry carries a {@code reference_no} string that is non-blank after
     * trimming. The server keeps {@code reference_no} unique per customer
     * among active shipments, so replaying such a request cannot create a
     * second shipment.
     */
    public static boolean allEntriesHaveReferenceNo(Map<String, Object> body) {
        if (body == null) {
            return false;
        }
        Object shipments = body.get("shipments");
        if (!(shipments instanceof List) || ((List<?>) shipments).isEmpty()) {
            return false;
        }
        for (Object entry : (List<?>) shipments) {
            if (!(entry instanceof Map)) {
                return false;
            }
            Object ref = ((Map<?, ?>) entry).get("reference_no");
            if (!(ref instanceof String) || ((String) ref).trim().isEmpty()) {
                return false;
            }
        }
        return true;
    }
}
