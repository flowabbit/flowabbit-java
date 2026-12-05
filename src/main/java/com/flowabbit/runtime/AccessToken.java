package com.flowabbit.runtime;

/** Immutable OAuth2 access token + expiry. */
public final class AccessToken {

    private final String value;
    private final double expiresAt;
    private final String tokenType;

    public AccessToken(String value, double expiresAt, String tokenType) {
        this.value = value;
        this.expiresAt = expiresAt;
        this.tokenType = tokenType == null ? "Bearer" : tokenType;
    }

    public AccessToken(String value, double expiresAt) {
        this(value, expiresAt, "Bearer");
    }

    public String getValue() {
        return value;
    }

    public double getExpiresAt() {
        return expiresAt;
    }

    public String getTokenType() {
        return tokenType;
    }
}
