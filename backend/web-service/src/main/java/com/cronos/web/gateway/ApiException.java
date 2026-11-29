package com.cronos.web.gateway;

/** An error answer from the API: the services always reply {error, code}. status 0 means the gateway was unreachable. */
public class ApiException extends RuntimeException {
    private final int status;
    private final String code;

    public ApiException(int status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public int status() { return status; }
    public String code() { return code; }
    public boolean unreachable() { return status == 0; }
    public boolean notFound() { return status == 404; }

    /** The server's own explanation when there is one, otherwise the given fallback. */
    public String messageOr(String fallback) {
        if (unreachable()) return "We could not reach the server. Check your connection and try again.";
        return getMessage() == null || getMessage().isBlank() ? fallback : getMessage();
    }
}
