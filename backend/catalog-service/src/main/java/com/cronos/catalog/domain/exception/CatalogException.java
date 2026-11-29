package com.cronos.catalog.domain.exception;

/**
 * Business error. It says what went wrong (kind + stable code); turning it into an HTTP status is the web adapter's job.
 */
public class CatalogException extends RuntimeException {

    public enum Kind { INVALID, NOT_FOUND, CONFLICT, UNAVAILABLE }

    private final Kind kind;
    private final String code;

    public CatalogException(Kind kind, String code, String message) {
        super(message);
        this.kind = kind;
        this.code = code;
    }

    public Kind getKind() { return kind; }
    public String getCode() { return code; }

    public static CatalogException notFound(String what) {
        return new CatalogException(Kind.NOT_FOUND, "NOT_FOUND", what + " not found");
    }

    public static CatalogException conflict(String code, String message) {
        return new CatalogException(Kind.CONFLICT, code, message);
    }

    public static CatalogException invalid(String message) {
        return new CatalogException(Kind.INVALID, "BAD_REQUEST", message);
    }

    public static CatalogException unavailable(String code, String message) {
        return new CatalogException(Kind.UNAVAILABLE, code, message);
    }
}
