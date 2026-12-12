package com.pps.smartenglish.media.service;

import java.util.regex.Pattern;

/** Tên hiển thị của file trong thư viện media (PR 7d): chỉ để tìm và đọc, không bao giờ dùng làm khóa kho. */
public final class MediaNames {

    public static final int MAX = 255;
    private static final Pattern CONTROL = Pattern.compile("[\\p{Cntrl}\\p{Cf}]");
    private static final Pattern SPACES = Pattern.compile("\\s+");

    private MediaNames() {}

    /** Bỏ đường dẫn trình duyệt gửi kèm (C:\fakepath\...), ký tự điều khiển, cắt còn MAX ký tự; rỗng thành null. */
    public static String clean(String raw) {
        if (raw == null) {
            return null;
        }
        String s = raw.substring(Math.max(raw.lastIndexOf('/'), raw.lastIndexOf('\\')) + 1);
        s = SPACES.matcher(CONTROL.matcher(s).replaceAll(" ")).replaceAll(" ").strip();
        if (s.isEmpty()) {
            return null;
        }
        return s.length() <= MAX ? s : s.substring(0, s.offsetByCodePoints(0, s.codePointCount(0, MAX)));
    }
}
