package com.example.candidates.api;

import com.example.candidates.service.CandidateNotFoundException;
import com.example.candidates.service.DuplicateEmailException;
import com.example.candidates.service.InvalidRequestException;
import com.example.candidates.service.VersionMismatchException;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.web.firewall.RequestRejectedException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Turns every error into an RFC 9457 (formerly 7807) {@code application/problem+json} response.
 * Framework errors (malformed JSON, wrong method, ...) are handled by the base class; this class
 * adds the domain errors, field-level validation details, and a safe catch-all.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(CandidateNotFoundException.class)
    ProblemDetail handleNotFound(CandidateNotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, "Candidate not found", e.getMessage());
    }

    @ExceptionHandler(DuplicateEmailException.class)
    ProblemDetail handleDuplicateEmail(DuplicateEmailException e) {
        return problem(HttpStatus.CONFLICT, "Duplicate email", e.getMessage());
    }

    /** Covers both the explicit If-Match check and a concurrent update detected at flush time. */
    @ExceptionHandler({VersionMismatchException.class, ObjectOptimisticLockingFailureException.class})
    ProblemDetail handleVersionMismatch(RuntimeException e) {
        return problem(HttpStatus.PRECONDITION_FAILED, "Stale version",
                new VersionMismatchException().getMessage());
    }

    @ExceptionHandler(PreconditionRequiredException.class)
    ProblemDetail handlePreconditionRequired(PreconditionRequiredException e) {
        return problem(HttpStatus.PRECONDITION_REQUIRED, "If-Match required", e.getMessage());
    }

    @ExceptionHandler(InvalidRequestException.class)
    ProblemDetail handleInvalidRequest(InvalidRequestException e) {
        return problem(HttpStatus.BAD_REQUEST, "Invalid request", e.getMessage());
    }

    /** e.g. /candidates/not-a-uuid */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ProblemDetail handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        return problem(HttpStatus.BAD_REQUEST, "Invalid parameter",
                "'" + e.getName() + "' has an invalid value");
    }

    /** Spring Security's firewall blocks suspicious requests, e.g. control characters in headers. */
    @ExceptionHandler(RequestRejectedException.class)
    ProblemDetail handleRejected(RequestRejectedException e) {
        log.warn("Request rejected by firewall: {}", e.getClass().getSimpleName());
        return problem(HttpStatus.BAD_REQUEST, "Request rejected", "The request contains invalid characters");
    }

    /** Last resort. The details go to the log (with the correlation id), never to the client. */
    @ExceptionHandler(Exception.class)
    ProblemDetail handleUnexpected(Exception e) {
        log.error("Unhandled error", e);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Internal error",
                "An unexpected error occurred. Quote the X-Correlation-Id header when reporting it.");
    }

    /** Bean validation failures on request bodies and query parameters. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException e, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail body = problem(HttpStatus.BAD_REQUEST, "Validation failed",
                "One or more fields are invalid");
        body.setProperty("errors", e.getBindingResult().getAllErrors().stream()
                .map(GlobalExceptionHandler::toFieldError)
                .toList());
        return ResponseEntity.badRequest().body(body);
    }

    private static Map<String, String> toFieldError(ObjectError error) {
        if (error instanceof FieldError fieldError) {
            // Conversion failures (e.g. status=FOO) carry an unreadable framework message.
            String message = fieldError.isBindingFailure() ? "has an invalid value" : fieldError.getDefaultMessage();
            return Map.of("field", fieldError.getField(), "message", String.valueOf(message));
        }
        return Map.of("field", error.getObjectName(), "message", String.valueOf(error.getDefaultMessage()));
    }

    private static ProblemDetail problem(HttpStatus status, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        return problem;
    }
}
