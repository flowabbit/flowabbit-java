package com.flowabbit;

import com.flowabbit.http.HttpResponse;
import com.flowabbit.runtime.RateLimitInfo;

/**
 * A downloaded file (label, carrier form, handover sheet).
 *
 * <p>{@link #getContent()} is the response body as raw bytes, never parsed as
 * JSON; {@link #getContentType()} is the {@code Content-Type} header ({@code ""}
 * when absent); {@link #getFilename()} comes from {@code Content-Disposition}
 * when the server sends one ({@code null} otherwise) and is the server's
 * suggestion only: sanitize it before using it as a local path.
 */
public final class BinaryResponse {

    private final byte[] content;
    private final String contentType;
    private final String filename;
    private final RateLimitInfo rateLimit;
    private final String requestId;
    private final int httpStatus;
    private final HttpResponse raw;

    public BinaryResponse(byte[] content, String contentType, String filename, RateLimitInfo rateLimit,
                          String requestId, int httpStatus, HttpResponse raw) {
        this.content = content == null ? new byte[0] : content;
        this.contentType = contentType == null ? "" : contentType;
        this.filename = filename;
        this.rateLimit = rateLimit;
        this.requestId = requestId == null ? "" : requestId;
        this.httpStatus = httpStatus;
        this.raw = raw;
    }

    /** @return the response body bytes */
    public byte[] getContent() {
        return content;
    }

    public String getContentType() {
        return contentType;
    }

    /** @return the file name from {@code Content-Disposition}, or {@code null} */
    public String getFilename() {
        return filename;
    }

    public RateLimitInfo getRateLimit() {
        return rateLimit;
    }

    public String getRequestId() {
        return requestId;
    }

    public int getHttpStatus() {
        return httpStatus;
    }

    public HttpResponse getRaw() {
        return raw;
    }
}
