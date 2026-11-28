package com.duty.manager.controller;

import com.duty.manager.service.ServiceException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.lang.Nullable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Maps every exception to an RFC 7807 problem with the matching HTTP status. Standard Spring MVC errors
 * (malformed JSON, wrong parameter types, missing parameters, unknown routes) come from the parent class.
 * Messages never contain SQL, stack traces or Java method names.
 */
@Slf4j
@RestControllerAdvice
public class RestControllerExceptionHandler extends ResponseEntityExceptionHandler {

    /** One invalid input. {@code field} is null when the rule spans several fields. */
    public record FieldError(@Nullable String field, String message) {
    }

    @ExceptionHandler(ServiceException.class)
    public ResponseEntity<ProblemDetail> handleServiceException(ServiceException e, HttpServletRequest request) {
        return problem(e.getStatusCode(), e.getMessage(), request);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ProblemDetail> handleConstraintViolation(ConstraintViolationException e,
                                                                   HttpServletRequest request) {
        List<FieldError> errors = e.getConstraintViolations().stream()
                .map(RestControllerExceptionHandler::toFieldError)
                .sorted(Comparator.comparing((FieldError f) -> String.valueOf(f.field()))
                        .thenComparing(FieldError::message))
                .toList();
        ResponseEntity<ProblemDetail> response = problem(HttpStatus.BAD_REQUEST, "Validation failed", request);
        response.getBody().setProperty("errors", errors);
        return response;
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ProblemDetail> handleDataIntegrityViolation(DataIntegrityViolationException e,
                                                                      HttpServletRequest request) {
        log.warn("Data integrity violation on {}", request.getRequestURI(), e);
        return problem(HttpStatus.CONFLICT, "The request conflicts with existing data", request);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ProblemDetail> handleAuthentication(AuthenticationException e, HttpServletRequest request) {
        return problem(HttpStatus.UNAUTHORIZED, "Invalid email or password", request);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ProblemDetail> handleAccessDenied(AccessDeniedException e, HttpServletRequest request) {
        return problem(HttpStatus.FORBIDDEN, "You are not allowed to perform this action", request);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ProblemDetail> handleIllegalArgument(IllegalArgumentException e,
                                                               HttpServletRequest request) {
        log.warn("Rejected request to {}", request.getRequestURI(), e);
        return problem(HttpStatus.BAD_REQUEST, "Invalid request", request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnexpected(Exception e, HttpServletRequest request) {
        log.error("Unexpected error on {} {}", request.getMethod(), request.getRequestURI(), e);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected server error", request);
    }

    /** Adds the request path to problems produced by the standard Spring MVC handlers. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, @Nullable Object body, HttpHeaders headers,
                                                             HttpStatusCode statusCode, WebRequest request) {
        if (body instanceof ProblemDetail problem && problem.getInstance() == null
                && request instanceof ServletWebRequest servletRequest) {
            problem.setInstance(URI.create(servletRequest.getRequest().getRequestURI()));
        }
        return super.handleExceptionInternal(ex, body, headers, statusCode, request);
    }

    private static ResponseEntity<ProblemDetail> problem(HttpStatusCode status, String detail,
                                                         HttpServletRequest request) {
        return ResponseEntity.status(status)
                .contentType(org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON)
                .body(ApiProblems.of(status, detail, request.getRequestURI()));
    }

    /**
     * Turns "registerParticipant.dto.email" into "email" and "getParticipants.pageSize" into "pageSize".
     * A rule on a whole request body (e.g. "description or template") has no single field, so it gets null.
     */
    private static FieldError toFieldError(ConstraintViolation<?> violation) {
        List<String> properties = new ArrayList<>();
        String parameter = null;
        for (Path.Node node : violation.getPropertyPath()) {
            switch (node.getKind()) {
                case PARAMETER -> parameter = node.getName();
                case PROPERTY -> properties.add(node.getName());
                default -> {
                }
            }
        }
        if (!properties.isEmpty()) {
            return new FieldError(String.join(".", properties), violation.getMessage());
        }
        Object invalidValue = violation.getInvalidValue();
        boolean wholeBody = invalidValue != null
                && invalidValue.getClass().getPackageName().startsWith("com.duty.manager");
        return new FieldError(wholeBody ? null : parameter, violation.getMessage());
    }
}
