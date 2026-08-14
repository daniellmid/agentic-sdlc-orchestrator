package com.assessment.urlshortener.exception;

import com.assessment.urlshortener.constants.ServiceConstants;
import com.assessment.urlshortener.model.Error;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The one global handler for the whole API. WARN covers handled business
 * exceptions and 4xx; ERROR covers the catch-all, since an unexpected 5xx
 * must be visible to alerting. The catch-all never puts a stack trace, SQL
 * text, or exception message into the response — those are logged
 * server-side and the client gets only a {@code traceId} to correlate with.
 */
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    @ExceptionHandler(ApplicationException.class)
    public ResponseEntity<Error> handleApplicationException(ApplicationException ex) {
        String traceId = newTraceId();
        log.warn("Business exception [{}]: {}", traceId, ex.getHttpMessage());
        Error error = new Error(ex.getHttpCode(), ex.getHttpStatus(), ex.getHttpMessage(), ex.getDetails(), traceId);
        return ResponseEntity.status(ex.getHttpCode()).body(error);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Error> handleValidation(MethodArgumentNotValidException ex) {
        String traceId = newTraceId();
        log.warn("Validation failed [{}]: {}", traceId, ex.getMessage());
        List<Map<String, Object>> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
                .map(this::toFieldDetail)
                .toList();
        Error error = new Error(
                HttpStatus.BAD_REQUEST.value(), HttpStatus.BAD_REQUEST.name(),
                ServiceConstants.VALIDATION_FAILED_MESSAGE, fieldErrors, traceId);
        return ResponseEntity.badRequest().body(error);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Error> handleUnexpected(Exception ex) {
        String traceId = newTraceId();
        log.error("Unexpected error [{}]", traceId, ex);
        Error error = new Error(
                HttpStatus.INTERNAL_SERVER_ERROR.value(), HttpStatus.INTERNAL_SERVER_ERROR.name(),
                ServiceConstants.UNEXPECTED_ERROR_MESSAGE, null, traceId);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error);
    }

    private Map<String, Object> toFieldDetail(FieldError fieldError) {
        Object rejectedValue = fieldError.getRejectedValue();
        return Map.of(
                "field", fieldError.getField(),
                "issue", rejectedValue == null ? "missing" : "invalid",
                "rejectedValue", rejectedValue == null ? "" : rejectedValue,
                "message", String.valueOf(fieldError.getDefaultMessage()));
    }

    private String newTraceId() {
        return UUID.randomUUID().toString();
    }
}
