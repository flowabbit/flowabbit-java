package com.flowabbit.resources.bms;

import com.flowabbit.FlowabbitClient;

/** BMS resource namespaces: {@code client.bms().accounts()} and {@code client.bms().paymentMethods()}. */
public final class BmsResource {

    private final AccountsResource accounts;
    private final PaymentMethodsResource paymentMethods;

    public BmsResource(FlowabbitClient client) {
        this.accounts = new AccountsResource(client);
        this.paymentMethods = new PaymentMethodsResource(client);
    }

    public AccountsResource accounts() {
        return accounts;
    }

    public PaymentMethodsResource paymentMethods() {
        return paymentMethods;
    }
}
