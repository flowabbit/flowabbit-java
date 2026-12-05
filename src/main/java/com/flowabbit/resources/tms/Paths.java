package com.flowabbit.resources.tms;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Path and query building shared by the resource classes. Public only so that
 * resource packages other than {@code tms} can use it; treat as internal.
 */
public final class Paths {

    private static final char[] HEX = "0123456789ABCDEF".toCharArray();

    private Paths() {
    }

    /**
     * One path parameter, percent-encoded (only RFC 3986 unreserved
     * characters stay as they are). Every path parameter is required.
     */
    public static String segment(String name, String value) {
        if (value == null || value.isEmpty()) {
            throw new IllegalArgumentException(name + " is required");
        }
        if (value.equals(".") || value.equals("..")) {
            throw new IllegalArgumentException(name + " must not be '.' or '..'");
        }
        return encode(value);
    }

    /**
     * {@code path} plus the query string: keys sorted, {@code null} values left
     * out, booleans as {@code true} / {@code false}, keys and values
     * percent-encoded.
     */
    public static String withQuery(String path, Map<String, ?> query) {
        if (query == null || query.isEmpty()) {
            return path;
        }
        List<String> parts = new ArrayList<>();
        for (Map.Entry<String, ?> e : new TreeMap<String, Object>(query).entrySet()) {
            if (e.getValue() == null) {
                continue;
            }
            parts.add(encode(e.getKey()) + "=" + encode(String.valueOf(e.getValue())));
        }
        return parts.isEmpty() ? path : path + "?" + String.join("&", parts);
    }

    private static String encode(String value) {
        StringBuilder out = new StringBuilder();
        for (byte b : value.getBytes(StandardCharsets.UTF_8)) {
            int c = b & 0xFF;
            boolean unreserved = (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
                    || c == '-' || c == '.' || c == '_' || c == '~';
            if (unreserved) {
                out.append((char) c);
            } else {
                out.append('%').append(HEX[c >> 4]).append(HEX[c & 0x0F]);
            }
        }
        return out.toString();
    }
}
