package com.pps.smartenglish.shared.web;

/** Mẫu LIKE "có chứa" từ ô tìm kiếm: chữ thường, ký tự đặc biệt thoát bằng '!' (câu SQL dùng ESCAPE '!'). */
public final class LikePattern {

    private LikePattern() {}

    /** Rỗng/null trả chuỗi rỗng = không lọc. */
    public static String contains(String q) {
        return q == null || q.isBlank() ? ""
                : "%" + q.strip().toLowerCase().replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }
}
