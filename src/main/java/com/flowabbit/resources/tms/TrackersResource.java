package com.flowabbit.resources.tms;

import com.flowabbit.ApiResponse;
import com.flowabbit.FlowabbitClient;
import java.util.Map;

/** TMS trackers resource. */
public final class TrackersResource {

    private final FlowabbitClient client;

    public TrackersResource(FlowabbitClient client) {
        this.client = client;
    }

    /**
     * {@code POST /tms/trackers/query}: tracking by {@code shipment_ids} or
     * {@code tracking_nos}. Read-only, so it is retried like a GET.
     */
    public ApiResponse query(Map<String, Object> body) {
        return client.internalRequest("POST", "/tms/trackers/query", body, true);
    }
}
