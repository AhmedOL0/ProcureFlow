package com.procureflow.shared.web;

import java.util.HashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Single translation point from exceptions to the {@link ApiError} envelope.
 * Validation failures aggregate per-field messages; unknown failures become
 * a generic 500 without leaking internals (the traceId in the body matches
 * the error log line for support).
 */
@RestControllerAdvice
public class RestExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(RestExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiError> handleApi(ApiException ex) {
        return ResponseEntity.status(ex.getStatus())
                .body(ApiError.of(ex.getCode(), ex.getMessage(), ex.getDetails()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> details = new HashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            details.put(error.getField(), error.getDefaultMessage() == null ? "invalid" : error.getDefaultMessage());
        }
        return ResponseEntity.badRequest().body(ApiError.of("VALIDATION_FAILED", "Request validation failed", details));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleMalformedJson(HttpMessageNotReadableException ex) {
        return ResponseEntity.badRequest().body(ApiError.of("MALFORMED_JSON", "Request body is not valid JSON"));
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<ApiError> handleMissingHeader(MissingRequestHeaderException ex) {
        return ResponseEntity.badRequest()
                .body(ApiError.of("MISSING_HEADER", "Required header missing: " + ex.getHeaderName()));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiError> handleMissingParameter(MissingServletRequestParameterException ex) {
        return ResponseEntity.badRequest()
                .body(ApiError.of("MISSING_PARAMETER", "Required parameter missing: " + ex.getParameterName()));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        // A non-UUID value on a UUID route (e.g. /users/me before a literal
        // /me mapping exists) is a client fault, never a 500: without this,
        // every /{id} route answers INTERNAL_ERROR with a stack trace.
        return ResponseEntity.badRequest()
                .body(ApiError.of(
                        "INVALID_PATH_VARIABLE",
                        "Invalid path variable '" + ex.getName() + "': not a valid "
                                + simpleNameOf(ex.getRequiredType())));
    }

    private static String simpleNameOf(Class<?> type) {
        return type == null ? "value" : type.getSimpleName();
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiError> handleMethodNotAllowed(HttpRequestMethodNotSupportedException ex) {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .body(ApiError.of("METHOD_NOT_ALLOWED", "HTTP method not allowed for this path"));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiError> handleUnsupportedMediaType(HttpMediaTypeNotSupportedException ex) {
        return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
                .body(ApiError.of("UNSUPPORTED_MEDIA_TYPE", "Content type is not supported for this endpoint"));
    }

    @ExceptionHandler(HttpMediaTypeNotAcceptableException.class)
    public ResponseEntity<ApiError> handleNotAcceptable(HttpMediaTypeNotAcceptableException ex) {
        return ResponseEntity.status(HttpStatus.NOT_ACCEPTABLE)
                .body(ApiError.of("NOT_ACCEPTABLE", "No acceptable response representation"));
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<ApiError> handleMissingPart(MissingServletRequestPartException ex) {
        return ResponseEntity.badRequest()
                .body(ApiError.of("MISSING_PART", "Required multipart part missing: " + ex.getRequestPartName()));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> handleDataIntegrity(DataIntegrityViolationException ex) {
        // A unique/FK/check violation that escaped a use-case pre-check is a
        // client conflict, never a 500. Known unique constraints get an
        // actionable code; everything else keeps the generic conflict.
        String message = ex.getMostSpecificCause() == null
                ? ""
                : ex.getMostSpecificCause().getMessage();
        ApiError error = knownConflict(message);
        return ResponseEntity.status(HttpStatus.CONFLICT).body(error);
    }

    private static ApiError knownConflict(String databaseMessage) {
        if (databaseMessage == null) {
            return ApiError.of("CONFLICT", "Request conflicts with existing data");
        }
        String text = databaseMessage.toLowerCase(java.util.Locale.ROOT);
        if (text.contains("uq_supplier_performances_supplier_period")) {
            return ApiError.of("PERFORMANCE_EXISTS", "A scorecard for this period already exists");
        }
        if (text.contains("uq_supplier_categories_tenant_name")) {
            return ApiError.of("CATEGORY_EXISTS", "A category with this name already exists");
        }
        if (text.contains("uq_departments_tenant_name")) {
            return ApiError.of("DEPARTMENT_EXISTS", "A department with this name already exists");
        }
        if (text.contains("tenants_slug_key")) {
            return ApiError.of("TENANT_EXISTS", "This workspace slug is already taken");
        }
        if (text.contains("uq_suppliers_tenant_name")) {
            return ApiError.of("SUPPLIER_EXISTS", "A supplier with this name already exists");
        }
        if (text.contains("uq_purchase_requests_tenant_requester_key")) {
            return ApiError.of("DUPLICATE_REQUEST", "This idempotency key was already used");
        }
        if (text.contains("uq_invoice_payments_tenant_reference")) {
            return ApiError.of("DUPLICATE_PAYMENT_REFERENCE", "This payment reference was already used");
        }
        if (text.contains("uq_order_receipts_tenant_reference")) {
            return ApiError.of("DUPLICATE_RECEIPT_REFERENCE", "This receipt reference was already used");
        }
        if (text.contains("uq_invoices_tenant_number")) {
            return ApiError.of("DUPLICATE_NUMBER", "This invoice number already exists");
        }
        return ApiError.of("CONFLICT", "Request conflicts with existing data");
    }

    @ExceptionHandler({AuthenticationException.class})
    public ResponseEntity<ApiError> handleAuthentication(AuthenticationException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ApiError.of("UNAUTHENTICATED", "Authentication required"));
    }

    @ExceptionHandler({AccessDeniedException.class})
    public ResponseEntity<ApiError> handleAccessDenied(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ApiError.of("FORBIDDEN", "Insufficient permissions"));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiError> handleTooLargeUpload(MaxUploadSizeExceededException ex) {
        return ResponseEntity.badRequest()
                .body(ApiError.of("FILE_TOO_LARGE", "Uploaded file exceeds the 5 MB import limit"));
    }

    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<ApiError> handleBrokenUpload(MultipartException ex) {
        return ResponseEntity.badRequest()
                .body(ApiError.of("MALFORMED_UPLOAD", "Request is not a valid multipart upload"));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiError> handleUnknownPath(NoResourceFoundException ex) {
        // Unmapped public paths (docs disabled, stray probes) are client
        // faults: without this the generic handler answers 500 and scanners
        // read every typo as a server fault.
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ApiError.of("NOT_FOUND", "No such path: " + ex.getResourcePath()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnknown(Exception ex) {
        ApiError body = ApiError.of("INTERNAL_ERROR", "An unexpected error occurred");
        log.error("Unhandled error traceId={}", body.traceId(), ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body);
    }
}
