package com.pps.smartenglish.auth.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Học viên tự xóa tài khoản: gõ lại tên đăng nhập (hoặc email nếu có) để xác nhận; tài khoản có mật khẩu thì nhập thêm mật khẩu
 * (tài khoản chỉ đăng nhập Google không có mật khẩu nên bỏ trống). Nhận cả trường cũ "confirmEmail".
 */
public record DeleteAccountRequest(
        @Size(max = 200, message = "Mật khẩu quá dài") String password,
        @JsonAlias("confirmEmail") @NotBlank(message = "Nhập tên đăng nhập của bạn để xác nhận")
        @Size(max = 255, message = "Tên đăng nhập quá dài") String confirmIdentifier) {}
