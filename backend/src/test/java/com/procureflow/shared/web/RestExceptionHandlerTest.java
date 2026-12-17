package com.procureflow.shared.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** Every handler keeps the shared error envelope: status, code, message and traceId. */
class RestExceptionHandlerTest {

    private final RestExceptionHandler handler = new RestExceptionHandler();

    @Test
    void dataIntegrityViolationIsAConflictNotA500() {
        ResponseEntity<ApiError> response =
                handler.handleDataIntegrity(new DataIntegrityViolationException("duplicate"));

        assertError(response, HttpStatus.CONFLICT, "CONFLICT");
    }

    @Test
    void knownDatabaseConstraintsMapToActionableConflictCodes() {
        Map<String, String> mappings = Map.of(
                "uq_supplier_performances_supplier_period", "PERFORMANCE_EXISTS",
                "uq_supplier_categories_tenant_name", "CATEGORY_EXISTS",
                "uq_departments_tenant_name", "DEPARTMENT_EXISTS",
                "tenants_slug_key", "TENANT_EXISTS",
                "uq_suppliers_tenant_name", "SUPPLIER_EXISTS",
                "uq_purchase_requests_tenant_requester_key", "DUPLICATE_REQUEST",
                "uq_invoice_payments_tenant_reference", "DUPLICATE_PAYMENT_REFERENCE",
                "uq_order_receipts_tenant_reference", "DUPLICATE_RECEIPT_REFERENCE",
                "uq_invoices_tenant_number", "DUPLICATE_NUMBER");
        mappings.forEach((constraint, code) -> assertError(
                handler.handleDataIntegrity(new DataIntegrityViolationException("violates " + constraint)),
                HttpStatus.CONFLICT,
                code));

        assertError(
                handler.handleDataIntegrity(new DataIntegrityViolationException("some_other_constraint")),
                HttpStatus.CONFLICT,
                "CONFLICT");
    }

    @Test
    void apiExceptionPreservesStatusMessageAndDetails() {
        ApiException ex = new ApiException(
                HttpStatus.UNPROCESSABLE_CONTENT, "RULE_FAILED", "Rule failed", Map.of("field", "bad"));

        ResponseEntity<ApiError> response = handler.handleApi(ex);

        assertError(response, HttpStatus.UNPROCESSABLE_CONTENT, "RULE_FAILED");
        assertEquals("Rule failed", response.getBody().message());
        assertEquals("bad", response.getBody().details().get("field"));
    }

    @Test
    void validationAggregatesFieldErrorsAndDefaultsNullMessage() {
        BindingResult result = mock(BindingResult.class);
        when(result.getFieldErrors())
                .thenReturn(List.of(
                        new FieldError("req", "name", null), new FieldError("req", "amount", "must be positive")));
        MethodArgumentNotValidException ex = new MethodArgumentNotValidException(mock(MethodParameter.class), result);

        ResponseEntity<ApiError> response = handler.handleValidation(ex);

        assertError(response, HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        assertEquals("invalid", response.getBody().details().get("name"));
        assertEquals("must be positive", response.getBody().details().get("amount"));
    }

    @Test
    void malformedJsonMissingHeaderAndMissingParameterAre400() {
        assertError(
                handler.handleMalformedJson(new HttpMessageNotReadableException("bad", mock(HttpInputMessage.class))),
                HttpStatus.BAD_REQUEST,
                "MALFORMED_JSON");
        assertError(
                handler.handleMissingHeader(
                        new MissingRequestHeaderException("Idempotency-Key", mock(MethodParameter.class))),
                HttpStatus.BAD_REQUEST,
                "MISSING_HEADER");
        assertError(
                handler.handleMissingParameter(new MissingServletRequestParameterException("page", "int")),
                HttpStatus.BAD_REQUEST,
                "MISSING_PARAMETER");
        assertError(
                handler.handleMissingPart(new MissingServletRequestPartException("file")),
                HttpStatus.BAD_REQUEST,
                "MISSING_PART");
        assertError(
                handler.handleTooLargeUpload(new MaxUploadSizeExceededException(5_000_000)),
                HttpStatus.BAD_REQUEST,
                "FILE_TOO_LARGE");
        assertError(
                handler.handleBrokenUpload(new MultipartException("broken")),
                HttpStatus.BAD_REQUEST,
                "MALFORMED_UPLOAD");
    }

    @Test
    void typeMismatchNamesTheFieldAndExpectedType() {
        MethodArgumentTypeMismatchException uuid =
                new MethodArgumentTypeMismatchException("not-a-uuid", UUID.class, "id", null, null);
        ResponseEntity<ApiError> response = handler.handleTypeMismatch(uuid);

        assertError(response, HttpStatus.BAD_REQUEST, "INVALID_PATH_VARIABLE");
        assertTrue(response.getBody().message().contains("'id'"));
        assertTrue(response.getBody().message().contains("UUID"));

        MethodArgumentTypeMismatchException unknownType =
                new MethodArgumentTypeMismatchException("x", null, "id", null, null);
        assertTrue(handler.handleTypeMismatch(unknownType).getBody().message().contains("value"));
    }

    @Test
    void methodAndMediaTypeErrorsUseDedicatedStatuses() {
        assertError(
                handler.handleMethodNotAllowed(new HttpRequestMethodNotSupportedException("PATCH")),
                HttpStatus.METHOD_NOT_ALLOWED,
                "METHOD_NOT_ALLOWED");
        assertError(
                handler.handleUnsupportedMediaType(new HttpMediaTypeNotSupportedException("text/plain")),
                HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                "UNSUPPORTED_MEDIA_TYPE");
        assertError(
                handler.handleNotAcceptable(new HttpMediaTypeNotAcceptableException("application/xml")),
                HttpStatus.NOT_ACCEPTABLE,
                "NOT_ACCEPTABLE");
    }

    @Test
    void securityErrorsUse401And403Codes() {
        assertError(
                handler.handleAuthentication(new BadCredentialsException("bad")),
                HttpStatus.UNAUTHORIZED,
                "UNAUTHENTICATED");
        assertError(handler.handleAccessDenied(new AccessDeniedException("no")), HttpStatus.FORBIDDEN, "FORBIDDEN");
    }

    @Test
    void unknownPathIsNotFoundWithoutLeakingInternals() {
        ResponseEntity<ApiError> response =
                handler.handleUnknownPath(new NoResourceFoundException(HttpMethod.GET, "missing", "/api/v1/missing"));

        assertError(response, HttpStatus.NOT_FOUND, "NOT_FOUND");
        assertTrue(response.getBody().message().contains("/api/v1/missing"));
    }

    @Test
    void unexpectedFailureIsGeneric500WithoutExceptionText() {
        ResponseEntity<ApiError> response = handler.handleUnknown(new IllegalStateException("sensitive detail"));

        assertError(response, HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR");
        assertFalse(response.getBody().message().contains("sensitive detail"));
        assertFalse(response.getBody().message().contains("IllegalStateException"));
    }

    private static void assertError(ResponseEntity<ApiError> response, HttpStatus status, String code) {
        assertEquals(status, response.getStatusCode());
        ApiError body = response.getBody();
        assertNotNull(body);
        assertEquals(code, body.code());
        assertNotNull(body.message());
        assertFalse(body.message().isBlank());
        assertNotNull(body.traceId());
        assertFalse(body.traceId().isBlank());
        assertNotNull(body.timestamp());
    }
}
