package com.pps.smartenglish.shared.error;

import jakarta.servlet.ServletException;
import jakarta.validation.ConstraintViolation;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private static final Pattern OWN_TEMPLATE = Pattern.compile("\\{([a-z0-9_]+)}");

    private final ErrorMessages messages;

    GlobalExceptionHandler(ErrorMessages messages) {
        this.messages = messages;
    }

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ApiError> api(ApiException e) {
        Map<String, Object> details = new LinkedHashMap<>(e.getDetails());
        Map<String, String> codes = new LinkedHashMap<>();
        e.getFields().forEach((field, m) -> {
            details.put(field, messages.text(m));
            codes.put(field, m.code());
        });
        var body = ApiError.of(e.getCode(), messages.text(e), e.getRetryAfterSeconds() != null, details, codes);
        var res = ResponseEntity.status(e.getStatus());
        if (e.getRetryAfterSeconds() != null) {
            res.header(HttpHeaders.RETRY_AFTER, String.valueOf(e.getRetryAfterSeconds()));
        }
        return res.body(body);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError> validation(MethodArgumentNotValidException e) {
        Map<String, String> details = new LinkedHashMap<>();
        Map<String, String> codes = new LinkedHashMap<>();
        e.getBindingResult().getFieldErrors().forEach(f -> {
            if (details.containsKey(f.getField())) {
                return;
            }
            String message = f.getDefaultMessage();
            String code = null;
            if (!f.contains(ConstraintViolation.class)) { // sai kiểu khi bind: câu của Spring lộ chi tiết kỹ thuật
                code = "value_invalid";
                message = text(code);
            } else {
                var v = f.unwrap(ConstraintViolation.class);
                var own = OWN_TEMPLATE.matcher(v.getMessageTemplate());
                if (own.matches()) {
                    code = own.group(1);
                } else if (v.getMessageTemplate().startsWith("{jakarta.") || v.getMessageTemplate().startsWith("{org.hibernate.")) {
                    var annotation = v.getConstraintDescriptor().getAnnotation().annotationType().getSimpleName();
                    var attrs = v.getConstraintDescriptor().getAttributes();
                    code = "field_" + annotation.replaceAll("(?<=[a-z])(?=[A-Z])", "_").toLowerCase(Locale.ROOT);
                    // {0},{1} = min,max; hoặc {0} = value
                    message = attrs.containsKey("value") ? text(code, attrs.get("value")) : text(code, attrs.get("min"), attrs.get("max"));
                }
            }
            details.put(f.getField(), message);
            if (code != null) {
                codes.put(f.getField(), code);
            }
        });
        return build(HttpStatus.BAD_REQUEST, "validation_failed", details, codes);
    }

    /** Tham số query/path sai kiểu (ngày, số): 400 kèm tên tham số thay vì 500. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ApiError> typeMismatch(MethodArgumentTypeMismatchException e) {
        return invalidValue("validation_failed", e.getName());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadable(HttpMessageNotReadableException e) {
        // chỉ định danh trường khi Jackson biết đường dẫn (ví dụ passPct không nguyên)
        String field = e.getCause() instanceof com.fasterxml.jackson.databind.JsonMappingException jme && !jme.getPath().isEmpty()
                ? jme.getPath().get(jme.getPath().size() - 1).getFieldName() : null;
        return invalidValue("malformed_request", field);
    }

    /** Vượt trần multipart của servlet (spring.servlet.multipart): báo 400 cùng mã với trần của chính tính năng nhập file. */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<ApiError> tooLarge(MaxUploadSizeExceededException e) {
        return build(HttpStatus.BAD_REQUEST, "import_file_too_large", Map.of(), Map.of());
    }

    /** Các lỗi MVC có sẵn mã HTTP (404 không có route, 405, 415...). */
    @ExceptionHandler(ServletException.class)
    ResponseEntity<ApiError> mvc(ServletException ex) {
        if (!(ex instanceof ErrorResponse e)) {
            return unexpected(ex);
        }
        HttpStatusCode s = e.getStatusCode();
        String code = switch (s.value()) {
            case 404 -> "not_found";
            case 405 -> "method_not_allowed";
            case 415 -> "unsupported_media_type";
            default -> "bad_request";
        };
        return ResponseEntity.status(s).body(ApiError.of(code, text(code), false, Map.of()));
    }

    /** Deadlock hoặc không lấy được khóa: PostgreSQL đã hủy trọn transaction nên gọi lại là an toàn. */
    @ExceptionHandler(PessimisticLockingFailureException.class)
    ResponseEntity<ApiError> lockFailed(PessimisticLockingFailureException e) {
        log.warn("Lock conflict, transaction rolled back", e); // vẫn phải thấy trong log: thường là hai đường ghi khóa ngược thứ tự
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiError.of("lock_conflict", text("lock_conflict"), true, Map.of()));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> unexpected(Exception e) {
        if (unstorableText(e)) {
            return build(HttpStatus.BAD_REQUEST, "malformed_request", Map.of(), Map.of());
        }
        log.error("Unhandled error", e);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "internal_error", Map.of(), Map.of());
    }

    /** PostgreSQL không lưu được ký tự NUL (22021 với text, 22P05 với jsonb): lỗi của dữ liệu gửi lên, không phải của máy chủ. */
    private static boolean unstorableText(Throwable e) {
        for (; e != null; e = e.getCause()) {
            if (e instanceof SQLException sql && ("22021".equals(sql.getSQLState()) || "22P05".equals(sql.getSQLState()))) {
                return true;
            }
        }
        return false;
    }

    private ResponseEntity<ApiError> invalidValue(String code, String field) {
        return field == null
                ? build(HttpStatus.BAD_REQUEST, code, Map.of(), Map.of())
                : build(HttpStatus.BAD_REQUEST, code, Map.of(field, text("value_invalid")), Map.of(field, "value_invalid"));
    }

    private String text(String code, Object... args) {
        return messages.text(Msg.of(code, args));
    }

    private ResponseEntity<ApiError> build(HttpStatus s, String code, Map<String, String> details, Map<String, String> codes) {
        return ResponseEntity.status(s).body(ApiError.of(code, text(code), false, details, codes));
    }
}
