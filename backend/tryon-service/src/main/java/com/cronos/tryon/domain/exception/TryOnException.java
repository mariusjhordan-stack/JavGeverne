package com.cronos.tryon.domain.exception;

/**
 * Business error. It says what went wrong (kind + stable code); turning it into an HTTP status is the web adapter's job.
 */
public class TryOnException extends RuntimeException {

    public enum Kind { INVALID, NOT_FOUND, CONFLICT, UNAVAILABLE }

    public static final String INVALID_TRAITS = "INVALID_TRAITS";
    public static final String INVALID_IMAGE = "INVALID_IMAGE";
    public static final String CATALOG_UNAVAILABLE = "CATALOG_UNAVAILABLE";

    private final Kind kind;
    private final String code;

    public TryOnException(Kind kind, String code, String message) {
        super(message);
        this.kind = kind;
        this.code = code;
    }

    public Kind getKind() { return kind; }
    public String getCode() { return code; }

    public static TryOnException notFound(String what) {
        return new TryOnException(Kind.NOT_FOUND, "NOT_FOUND", what + " not found");
    }

    public static TryOnException conflict(String code, String message) {
        return new TryOnException(Kind.CONFLICT, code, message);
    }

    public static TryOnException invalid(String code, String message) {
        return new TryOnException(Kind.INVALID, code, message);
    }

    public static TryOnException unavailable(String code, String message) {
        return new TryOnException(Kind.UNAVAILABLE, code, message);
    }
}
