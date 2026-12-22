package com.flowabbit.resources.bms;

import com.flowabbit.ApiResponse;
import com.flowabbit.FlowabbitClient;

/** BMS saved payment methods resource. */
public final class PaymentMethodsResource {

    private final FlowabbitClient client;

    public PaymentMethodsResource(FlowabbitClient client) {
        this.client = client;
    }

    /**
     * {@code GET /bms/payment-methods}: your saved payment methods that allow
     * automatic charges, with the currencies each can pay in now. Use an
     * {@code id} as {@code body.payment.saved_payment_method_id} when you
     * create or split shipments.
     */
    public ApiResponse list() {
        return client.internalRequest("GET", "/bms/payment-methods", null, false);
    }
}
