package com.flowabbit.resources.bms;

import com.flowabbit.FlowabbitClient;

/** BMS resource namespaces: {@code client.bms().accounts()}. */
public final class BmsResource {

    private final AccountsResource accounts;

    public BmsResource(FlowabbitClient client) {
        this.accounts = new AccountsResource(client);
    }

    public AccountsResource accounts() {
        return accounts;
    }
}
