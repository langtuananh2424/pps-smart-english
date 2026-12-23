package com.pps.smartenglish.shared.error;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;

/**
 * Lỗi nghiệp vụ có mã ổn định cho client; GlobalExceptionHandler dựng envelope từ đây và dịch theo Accept-Language.
 * Tạo bằng of()/invalid() rồi nối message(), field(), details() khi cần.
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private Msg msg;
    private final Map<String, Msg> fields = new LinkedHashMap<>();
    private Map<String, ?> details;
    private Long retryAfterSeconds;

    private ApiException(HttpStatus status, String code, Msg msg, Map<String, ?> details, Long retryAfterSeconds) {
        this.status = status;
        this.code = code;
        this.msg = msg;
        this.details = details;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    /** code vừa là error.code vừa là khóa câu lỗi; args điền vào {0}, {1}. */
    public static ApiException of(HttpStatus status, String code, Object... args) {
        return new ApiException(status, code, Msg.of(code, args), Map.of(), null);
    }

    /** Lỗi nhập liệu một trường: error.code = validation_failed, details[field] và detailCodes[field]. */
    public static ApiException invalid(String field, String detailCode, Object... args) {
        return of(HttpStatus.BAD_REQUEST, "validation_failed").field(field, detailCode, args);
    }

    /** Dùng câu khác cho error.message, giữ nguyên error.code. */
    public ApiException message(String messageCode, Object... args) {
        msg = Msg.of(messageCode, args);
        return this;
    }

    public ApiException field(String field, String detailCode, Object... args) {
        fields.put(field, Msg.of(detailCode, args));
        return this;
    }

    /** Header Retry-After và error.retryable. */
    public ApiException retryAfter(long seconds) {
        retryAfterSeconds = seconds;
        return this;
    }

    /** Dữ liệu thô trong error.details (id, số...), không dịch. */
    public ApiException details(Map<String, ?> data) {
        details = data;
        return this;
    }

    public static ApiException unauthenticated() {
        return of(HttpStatus.UNAUTHORIZED, "unauthenticated");
    }

    public static ApiException rateLimited(long retryAfterSeconds) {
        long seconds = Math.max(1, retryAfterSeconds);
        // Trả cả trong details vì trình duyệt không cho JS đọc header Retry-After khi khác origin (SEC-02: báo thời gian chờ).
        return new ApiException(HttpStatus.TOO_MANY_REQUESTS, "rate_limited", Msg.of("rate_limited"),
                Map.of("retryAfterSeconds", seconds), seconds);
    }

    /** Cho log: mã và tham số. Câu cho người dùng lấy qua ErrorMessages.text(e). */
    @Override
    public String getMessage() {
        return fields.isEmpty() ? msg.toString() : msg + " " + fields;
    }

    /** Public để lỗi trả trong body 200 giữ được mã và tham số. */
    public Msg getMsg() {
        return msg;
    }

    public Map<String, Msg> getFields() {
        return fields;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }

    public Map<String, ?> getDetails() {
        return details;
    }

    public Long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
