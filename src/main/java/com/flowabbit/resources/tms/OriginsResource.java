package com.flowabbit.resources.tms;

import com.flowabbit.ApiResponse;
import com.flowabbit.FlowabbitClient;

/** TMS origins resource. */
public final class OriginsResource {

    private final FlowabbitClient client;

    public OriginsResource(FlowabbitClient client) {
        this.client = client;
    }

    /** {@code GET /tms/origins}: the ship-from origins available to you. */
    public ApiResponse list() {
        return client.internalRequest("GET", "/tms/origins", null, false);
    }
}
