package com.pps.smartenglish.auth.service;

import java.text.Normalizer;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Luật tên đăng nhập (D-208): 3–30 ký tự, chữ thường a–z, số, dấu chấm, gạch dưới; bắt đầu bằng chữ hoặc số.
 * Không có '@' nên chuỗi đăng nhập có '@' luôn là email; không có '-' nên tên giữ chỗ "deleted-{id}" của tài khoản đã xóa
 * không bao giờ trùng tên người dùng chọn.
 */
public final class Usernames {

    public static final int MIN = 3;
    public static final int MAX = 30;
    /** Hằng chuỗi để dùng được trong @Pattern; khớp MIN, MAX. */
    public static final String REGEX = "^[a-z0-9][a-z0-9._]{2,29}$";
    private static final Pattern VALID = Pattern.compile(REGEX);
    public static final String RULE = "Tên đăng nhập gồm " + MIN + "–" + MAX
            + " ký tự: chữ không dấu, số, dấu chấm hoặc gạch dưới, bắt đầu bằng chữ hoặc số";

    private Usernames() {}

    /** Bỏ khoảng trắng hai đầu, chữ thường; null giữ null. */
    public static String normalize(String raw) {
        return raw == null ? null : raw.strip().toLowerCase(Locale.ROOT);
    }

    public static boolean valid(String normalized) {
        return normalized != null && VALID.matcher(normalized).matches();
    }

    /** Chuỗi đăng nhập có '@' là email, không thì là tên đăng nhập. */
    public static boolean looksLikeEmail(String identifier) {
        return identifier != null && identifier.indexOf('@') >= 0;
    }

    /**
     * Tên tự sinh (đăng nhập Google, admin cũ không cấu hình tên): phần trước '@' bỏ dấu và ký tự lạ, thiếu thì thêm "user",
     * trùng thì nối số 2, 3... taken trả true nếu tên đã có người dùng.
     */
    public static String generate(String seed, Predicate<String> taken) {
        String local = seed == null ? "" : seed.contains("@") ? seed.substring(0, seed.indexOf('@')) : seed;
        String base = Normalizer.normalize(local.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replace('đ', 'd').replaceAll("[^a-z0-9._]", "").replaceAll("^[._]+", "");
        if (base.length() < MIN) {
            base = "user" + base;
        }
        base = base.substring(0, Math.min(base.length(), MAX - 6)); // chừa chỗ cho số nối thêm
        if (!taken.test(base)) {
            return base;
        }
        for (int i = 2; ; i++) {
            String candidate = base + i;
            if (!taken.test(candidate)) {
                return candidate;
            }
        }
    }
}
