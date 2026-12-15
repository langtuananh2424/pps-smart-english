package com.pps.smartenglish.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Học viên tự xóa tài khoản: gõ lại email để xác nhận; tài khoản có mật khẩu thì nhập thêm mật khẩu
 * (tài khoản chỉ đăng nhập Google không có mật khẩu nên bỏ trống).
 */
public record DeleteAccountRequest(
        @Size(max = 200, message = "Mật khẩu quá dài") String password,
        @NotBlank(message = "Nhập email của bạn để xác nhận")
        @Size(max = 255, message = "Email quá dài") String confirmEmail) {}
