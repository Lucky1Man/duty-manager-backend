package com.dutydesk.contract.support;

/**
 * HTTP status codes the contract expects, in one place.
 *
 * <p>Constants marked QUIRK reproduce what the monolith does today rather than what a clean REST API
 * would do. They are listed in contract-tests/README.md. To change the contract (for example to return
 * a real 404), change the constant here and fix the monolith; every test that relies on it follows.
 */
public final class Expect {

    public static final int OK = 200;
    public static final int CREATED = 201;
    public static final int BAD_REQUEST = 400;
    public static final int UNAUTHORIZED = 401;

    /** QUIRK Q1: a missing resource is answered with 400 (the error body may say NOT_FOUND). Clean value: 404. */
    public static final int NOT_FOUND = 400;

    /** QUIRK Q2: a role that may not call an endpoint gets 401, not 403. Clean value: 403. */
    public static final int FORBIDDEN = 401;

    /** QUIRK Q1: acting on another participant's execution fact is answered with 400. Clean value: 403. */
    public static final int NOT_OWNER = 400;

    /** An id inside the request body points to nothing (executor, execution fact). Clean value: 404 or 422. */
    public static final int UNKNOWN_REFERENCE = 400;

    private Expect() {
    }
}
