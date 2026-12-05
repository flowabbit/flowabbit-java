package com.flowabbit.resources.bms;

import com.flowabbit.ApiResponse;
import com.flowabbit.FlowabbitClient;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** BMS accounts (wallets) resource. */
public final class AccountsResource {

    private final FlowabbitClient client;

    public AccountsResource(FlowabbitClient client) {
        this.client = client;
    }

    /** {@code GET /bms/accounts}: your wallets, one per currency. */
    public ApiResponse list() {
        return list(null);
    }

    /**
     * {@code GET /bms/accounts?currency=...}: the wallet in {@code currency}
     * (ISO 4217, upper case, e.g. {@code USD}); {@code null} lists every currency.
     */
    public ApiResponse list(String currency) {
        String path = currency == null
                ? "/bms/accounts"
                : "/bms/accounts?currency=" + URLEncoder.encode(currency, StandardCharsets.UTF_8).replace("+", "%20");
        return client.internalRequest("GET", path, null, false);
    }
}
