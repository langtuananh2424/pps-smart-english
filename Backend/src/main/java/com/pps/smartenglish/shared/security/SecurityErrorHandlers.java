package com.pps.smartenglish.shared.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.shared.error.ApiError;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

/** 401/403 do Spring Security dùng cùng envelope với phần còn lại của API. */
@Component
class SecurityErrorHandlers implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final ObjectMapper mapper;

    SecurityErrorHandlers(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public void commence(HttpServletRequest req, HttpServletResponse res, AuthenticationException e) throws IOException {
        if (e.getCause() instanceof ActiveUserJwtDecoder.AccountLockedException) {
            write(res, HttpStatus.UNAUTHORIZED, "account_locked", "Tài khoản đã bị khóa");
            return;
        }
        if (e.getCause() instanceof ActiveUserJwtDecoder.AccountDeletedException) {
            write(res, HttpStatus.UNAUTHORIZED, "account_deleted", "Tài khoản đã bị xóa");
            return;
        }
        write(res, HttpStatus.UNAUTHORIZED, "unauthenticated", "Bạn cần đăng nhập");
    }

    @Override
    public void handle(HttpServletRequest req, HttpServletResponse res, AccessDeniedException e) throws IOException {
        write(res, HttpStatus.FORBIDDEN, "forbidden", "Bạn không có quyền thực hiện thao tác này");
    }

    /** FR-AUTH-04: tài khoản giáo vụ cấp chưa thiết lập lần đầu; web chuyển sang màn thiết lập theo mã này. */
    void setupRequired(HttpServletResponse res) throws IOException {
        write(res, HttpStatus.FORBIDDEN, "account_setup_required", "Bạn cần đổi mật khẩu và xác nhận thông tin trước khi vào học");
    }

    private void write(HttpServletResponse res, HttpStatus status, String code, String message) throws IOException {
        res.setStatus(status.value());
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding("UTF-8");
        mapper.writeValue(res.getWriter(), ApiError.of(code, message, false, Map.of()));
    }
}
