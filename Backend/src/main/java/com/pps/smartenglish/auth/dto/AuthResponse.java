package com.pps.smartenglish.auth.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/** refreshToken chỉ có khi client gửi X-Client: mobile (D-94); web nhận qua cookie nên trường này vắng. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AuthResponse(String accessToken, long expiresIn, UserSummary user, String refreshToken) {

    public AuthResponse(String accessToken, long expiresIn, UserSummary user) {
        this(accessToken, expiresIn, user, null);
    }

    public AuthResponse withRefreshToken(String token) {
        return new AuthResponse(accessToken, expiresIn, user, token);
    }

    /** roleName: tên hiển thị của role trong bảng roles (thêm sau, có thể vắng). setupRequired: tài khoản giáo vụ cấp chưa thiết lập lần đầu (FR-AUTH-04); web chuyển tới màn thiết lập. */
    public record UserSummary(Long id, String displayName, String role, @JsonInclude(JsonInclude.Include.NON_NULL) String roleName, boolean setupRequired) {}
}
