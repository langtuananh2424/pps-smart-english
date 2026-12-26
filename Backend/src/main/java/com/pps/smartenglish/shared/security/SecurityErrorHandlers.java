package com.pps.smartenglish.shared.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.shared.error.ApiError;
import com.pps.smartenglish.shared.error.ErrorMessages;
import com.pps.smartenglish.shared.error.Msg;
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
import org.springframework.web.servlet.LocaleResolver;

/** 401/403 do Spring Security dùng cùng envelope với phần còn lại của API. */
@Component
class SecurityErrorHandlers implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final ObjectMapper mapper;

    private final ErrorMessages messages;
    private final LocaleResolver locales;

    // chạy ngoài DispatcherServlet nên tự lấy ngôn ngữ từ request
    SecurityErrorHandlers(ObjectMapper mapper, ErrorMessages messages, LocaleResolver locales) {
        this.mapper = mapper;
        this.messages = messages;
        this.locales = locales;
    }

    @Override
    public void commence(HttpServletRequest req, HttpServletResponse res, AuthenticationException e) throws IOException {
        if (e.getCause() instanceof ActiveUserJwtDecoder.AccountLockedException) {
            write(req, res, HttpStatus.UNAUTHORIZED, "account_locked", "account_locked");
            return;
        }
        if (e.getCause() instanceof ActiveUserJwtDecoder.AccountDeletedException) {
            write(req, res, HttpStatus.UNAUTHORIZED, "account_deleted", "account_deleted");
            return;
        }
        write(req, res, HttpStatus.UNAUTHORIZED, "unauthenticated", "login_required");
    }

    @Override
    public void handle(HttpServletRequest req, HttpServletResponse res, AccessDeniedException e) throws IOException {
        write(req, res, HttpStatus.FORBIDDEN, "forbidden", "forbidden");
    }

    /** FR-AUTH-04: tài khoản giáo vụ cấp chưa thiết lập lần đầu; web chuyển sang màn thiết lập theo mã này. */
    void setupRequired(HttpServletRequest req, HttpServletResponse res) throws IOException {
        write(req, res, HttpStatus.FORBIDDEN, "account_setup_required", "account_setup_required");
    }

    private void write(HttpServletRequest req, HttpServletResponse res, HttpStatus status, String code, String messageCode)
            throws IOException {
        String message = messages.text(Msg.of(messageCode), locales.resolveLocale(req));
        res.setStatus(status.value());
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding("UTF-8");
        mapper.writeValue(res.getWriter(), ApiError.of(code, message, false, Map.of()));
    }
}
