package com.pps.smartenglish.auth.dto;

/** Phần tài khoản (không phải hồ sơ) mà module khác được phép thấy. */
/** hasPassword: false với tài khoản chỉ đăng nhập Google (màn xóa tài khoản không hỏi mật khẩu). */
/** email null khi tài khoản không có email (D-208). */
public record AccountInfo(Long id, String username, String email, boolean emailVerified, String role, boolean hasPassword) {}
