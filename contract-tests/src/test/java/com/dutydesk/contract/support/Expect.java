package com.dutydesk.contract.support;

/** HTTP status codes of the contract, in one place. */
public final class Expect {

    public static final int OK = 200;
    public static final int CREATED = 201;
    public static final int NO_CONTENT = 204;

    /** Malformed or invalid input: bad JSON, failed validation, wrong parameter type, invalid header. */
    public static final int BAD_REQUEST = 400;
    /** No token, an invalid or expired token, or wrong login credentials. */
    public static final int UNAUTHORIZED = 401;
    /** The caller's role may not do this. */
    public static final int FORBIDDEN = 403;
    /** The caller may not act on another participant's data, or testifies their own fact. */
    public static final int NOT_OWNER = 403;
    /** The resource in the path does not exist. */
    public static final int NOT_FOUND = 404;
    /** The request clashes with the current state: duplicate, already finished, already testified. */
    public static final int CONFLICT = 409;
    /** An id inside the request body (executor, template) points to nothing. */
    public static final int UNKNOWN_REFERENCE = 422;

    private Expect() {
    }
}
