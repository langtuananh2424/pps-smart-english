package com.pps.smartenglish.shared.web;

/** NFR-SEC-04: che email học viên trong danh sách (la***@gmail.com). */
public final class EmailMask {

    private EmailMask() {}

    /** Không có '@' thì là tên đăng nhập (COALESCE(email, username)), giữ nguyên. */
    public static String mask(String email) {
        if (email == null) {
            return null;
        }
        int at = email.lastIndexOf('@');
        if (at < 0) {
            return email;
        }
        return email.substring(0, at > 2 ? 2 : Math.min(at, 1)) + "***" + email.substring(at);
    }
}
