package com.pps.smartenglish.shared.security;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

/**
 * Sau khi xác minh chữ ký, từ chối token của tài khoản không còn ACTIVE (FR-ADM-07, D-184): khóa phải có hiệu lực ngay,
 * không đợi access token hết hạn. Mỗi request có Bearer tốn đúng một truy vấn theo khóa chính.
 */
class ActiveUserJwtDecoder implements JwtDecoder {

    /** Phân biệt với token sai để SecurityErrorHandlers trả mã account_locked. */
    static final class AccountLockedException extends BadJwtException {
        AccountLockedException() {
            super("account_locked");
        }
    }

    /** Học viên đã tự xóa tài khoản: web dọn phiên, không hiện thông báo khóa. */
    static final class AccountDeletedException extends BadJwtException {
        AccountDeletedException() {
            super("account_deleted");
        }
    }

    private final JwtDecoder delegate;
    private final JdbcTemplate jdbc;

    ActiveUserJwtDecoder(JwtDecoder delegate, JdbcTemplate jdbc) {
        this.delegate = delegate;
        this.jdbc = jdbc;
    }

    @Override
    public Jwt decode(String token) throws JwtException {
        Jwt jwt = delegate.decode(token);
        long id;
        try {
            id = Long.parseLong(jwt.getSubject());
        } catch (NumberFormatException e) {
            throw new BadJwtException("Invalid sub claim");
        }
        var status = jdbc.queryForList("select status from users where id = ?", String.class, id);
        if (!status.isEmpty() && "DELETED".equals(status.get(0))) {
            throw new AccountDeletedException();
        }
        if (status.isEmpty() || !"ACTIVE".equals(status.get(0))) {
            throw new AccountLockedException();
        }
        return jwt;
    }
}
