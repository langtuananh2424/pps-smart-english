package com.pps.smartenglish.exercise.bulk;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.exercise.bulk.PlanModel.Entry;
import com.pps.smartenglish.exercise.service.CmsQuestionService.Prepared;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Phần dùng chung của các bộ kiểm gói: khóa, mã media, chữ đại diện cho giao diện. */
final class PlanSupport {

    static final int SUMMARY_MAX = 120;
    private static final Pattern KEY = Pattern.compile("[A-Za-z0-9._-]{1,64}");
    private static final Pattern MEDIA = Pattern.compile("M([1-9][0-9]{0,17})");

    private PlanSupport() {}

    /**
     * Kiểm khóa: bắt buộc với JSON, đúng ký tự và độ dài, duy nhất trong seen (khóa -> ref của mục đầu tiên).
     * @return true nếu dùng được để tra bản đã lưu
     */
    static boolean checkKey(Entry e, String key, boolean required, Map<String, String> seen) {
        if (key == null || key.isBlank()) {
            if (required) {
                e.error("key", "Bắt buộc có khóa (key)");
            }
            return false;
        }
        if (!KEY.matcher(key).matches()) {
            e.error("key", "Khóa chỉ gồm chữ, số, . _ - và tối đa 64 ký tự");
            return false;
        }
        String first = seen.putIfAbsent(key, e.ref);
        if (first != null) {
            e.error("key", "Khóa trùng với " + first);
            return false;
        }
        return true;
    }

    /** Mã media "M{id}" thành id; null nếu sai dạng. */
    static Long mediaId(String code) {
        if (code == null) {
            return null;
        }
        var m = MEDIA.matcher(code.strip());
        return m.matches() ? Long.parseLong(m.group(1)) : null;
    }

    static String abbreviate(String s) {
        return s == null || s.length() <= SUMMARY_MAX ? s : s.substring(0, SUMMARY_MAX) + "…";
    }

    /** Chữ đại diện cho giao diện: nội dung thật của dạng (đoạn điền, câu cần sửa...) hơn là lời hướng dẫn chung. */
    static String summary(Prepared p) {
        JsonNode payload = p.draft().payload();
        if (payload != null) {
            for (String f : List.of("text", "sentence", "task")) {
                if (payload.path(f).isTextual()) {
                    return abbreviate(payload.get(f).asText());
                }
            }
            if (payload.path("tokens").isArray()) {
                List<String> t = new ArrayList<>();
                payload.get("tokens").forEach(n -> t.add(n.asText()));
                return abbreviate(String.join(" ", t));
            }
        }
        return abbreviate(p.prompt());
    }
}
