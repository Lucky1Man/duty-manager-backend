package com.duty.manager.controller;

import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;

import java.net.URI;

/** Builds RFC 7807 error bodies. Every error the API returns has this shape. */
public final class ApiProblems {

    public static final String MEDIA_TYPE = "application/problem+json";

    private ApiProblems() {
    }

    public static ProblemDetail of(HttpStatusCode status, String detail, String requestPath) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setInstance(URI.create(requestPath));
        return problem;
    }
}
