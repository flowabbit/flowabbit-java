package com.flowabbit.resources.tms;

import com.flowabbit.ApiResponse;
import com.flowabbit.FlowabbitClient;
import java.util.Map;

/** TMS rates resource. */
public final class RatesResource {

    private final FlowabbitClient client;

    public RatesResource(FlowabbitClient client) {
        this.client = client;
    }

    /**
     * {@code POST /tms/rates}: quote {@code body.requests}. A quote charges
     * nothing, so it is retried like a GET; a retry may return new
     * {@code rate_id} values.
     */
    public ApiResponse list(Map<String, Object> body) {
        return client.internalRequest("POST", "/tms/rates", body, true);
    }
}
