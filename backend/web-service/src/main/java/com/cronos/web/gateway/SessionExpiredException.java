package com.cronos.web.gateway;

/** The session's tokens were refused and could not be renewed: the customer has to sign in again. */
public class SessionExpiredException extends ApiException {
    public SessionExpiredException() {
        super(401, "SESSION_EXPIRED", "Your session expired. Please sign in again.");
    }
}
