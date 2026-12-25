package com.pps.smartenglish.placement.service;

import java.util.Optional;
import java.util.regex.Pattern;

/** Số di động Việt Nam: lưu dạng 0xxxxxxxxx. */
final class VnPhone {

    private static final Pattern SEPARATORS = Pattern.compile("(?U)[\\s.()\\-]");
    private static final Pattern MOBILE = Pattern.compile("0[35789]\\d{8}");

    private VnPhone() {}

    static String stripSeparators(String raw) {
        return SEPARATORS.matcher(raw).replaceAll("");
    }

    static Optional<String> normalize(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        String s = stripSeparators(raw);
        if (s.startsWith("+84")) {
            s = "0" + s.substring(3);
        } else if (s.startsWith("84") && s.length() == 11) {
            s = "0" + s.substring(2);
        }
        return MOBILE.matcher(s).matches() ? Optional.of(s) : Optional.empty();
    }

    /** 090***4567; null giữ null. */
    static String mask(String phone) {
        return phone == null || phone.length() < 7 ? null : phone.substring(0, 3) + "***" + phone.substring(phone.length() - 4);
    }
}
