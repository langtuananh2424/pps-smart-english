package com.pps.smartenglish.shared.error;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.Map;
import org.slf4j.MDC;

/** Envelope lỗi chung: { "error": { code, message, requestId, retryable, details, detailCodes? } }. */
public record ApiError(Body error) {

    public record Body(String code, String message, String requestId, boolean retryable, Map<String, ?> details,
                       @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, String> detailCodes) {}

    public static ApiError of(String code, String message, boolean retryable, Map<String, ?> details) {
        return of(code, message, retryable, details, Map.of());
    }

    public static ApiError of(String code, String message, boolean retryable, Map<String, ?> details, Map<String, String> detailCodes) {
        return new ApiError(new Body(code, message, MDC.get("requestId"), retryable, details, detailCodes));
    }
}
