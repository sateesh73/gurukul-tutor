package com.gurukul.web;

import com.gurukul.dto.ApiErrorResponse;
import com.gurukul.util.CorrelationUtils;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidation(
            MethodArgumentNotValidException ex, HttpServletRequest request) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (FieldError fe : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.putIfAbsent(fe.getField(), fe.getDefaultMessage());
        }
        String corrId = CorrelationUtils.currentOrNone();
        log.warn("[corrId={}] VALIDATION_ERROR path={} fields={}", corrId, request.getRequestURI(), fieldErrors.keySet());
        return build(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Request validation failed",
                request.getRequestURI(), corrId, fieldErrors);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiErrorResponse> handleResponseStatus(
            ResponseStatusException ex, HttpServletRequest request) {
        HttpStatus status = HttpStatus.valueOf(ex.getStatusCode().value());
        String corrId = CorrelationUtils.currentOrNone();
        if (status.is5xxServerError()) {
            log.error("[corrId={}] SERVER_STATUS_ERROR status={} path={} reason={}",
                    corrId, status.value(), request.getRequestURI(), ex.getReason(), ex);
        } else {
            log.warn("[corrId={}] CLIENT_STATUS_ERROR status={} path={} reason={}",
                    corrId, status.value(), request.getRequestURI(), ex.getReason());
        }
        return build(status, status.name(), ex.getReason() != null ? ex.getReason() : status.getReasonPhrase(),
                request.getRequestURI(), corrId, null);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> handleAccessDenied(
            AccessDeniedException ex, HttpServletRequest request) {
        String corrId = CorrelationUtils.currentOrNone();
        log.warn("[corrId={}] ACCESS_DENIED path={} reason={}", corrId, request.getRequestURI(), ex.getMessage());
        return build(HttpStatus.FORBIDDEN, "FORBIDDEN", ex.getMessage(),
                request.getRequestURI(), corrId, null);
    }

    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<ApiErrorResponse> handleDuplicateKey(
            DuplicateKeyException ex, HttpServletRequest request) {
        String corrId = CorrelationUtils.currentOrNone();
        log.warn("[corrId={}] DUPLICATE_RESOURCE path={}", corrId, request.getRequestURI());
        return build(HttpStatus.CONFLICT, "CONFLICT", "Resource already exists",
                request.getRequestURI(), corrId, null);
    }

    @ExceptionHandler({IllegalArgumentException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ApiErrorResponse> handleBadRequest(
            Exception ex, HttpServletRequest request) {
        String corrId = CorrelationUtils.currentOrNone();
        log.warn("[corrId={}] BAD_REQUEST path={} reason={}", corrId, request.getRequestURI(), ex.getMessage());
        return build(HttpStatus.BAD_REQUEST, "BAD_REQUEST", ex.getMessage(),
                request.getRequestURI(), corrId, null);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleUnexpected(
            Exception ex, HttpServletRequest request) {
        String corrId = CorrelationUtils.currentOrNone();
        log.error("[corrId={}] UNHANDLED_EXCEPTION path={}", corrId, request.getRequestURI(), ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_SERVER_ERROR",
                "An unexpected error occurred. Reference correlationId=" + corrId,
                request.getRequestURI(), corrId, null);
    }

    private ResponseEntity<ApiErrorResponse> build(HttpStatus status, String error, String message,
                                                   String path, String corrId, Map<String, String> fieldErrors) {
        return ResponseEntity.status(status).body(new ApiErrorResponse(
                error, message, status.value(), path, corrId, Instant.now(), fieldErrors));
    }
}
