package com.pps.smartenglish.exercise.grading;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Locale;
import java.util.regex.Pattern;

/** Luật so đáp án gõ chữ trên máy chủ (D-202, mục 4.1). */
public final class TextMatch {

    /** Trần độ dài câu trả lời được so (P0: không so chuỗi khổng lồ); dài hơn là sai. */
    public static final int MAX_CHARS = 2000;

    private static final Pattern SPACES = Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern PUNCT = Pattern.compile("[.,!?;:]");
    private static final String TRAILING = " .,!?;:";

    private TextMatch() {}

    /** Dạng dùng để so và đếm từ. */
    public static String normalize(String raw, boolean dropPunct) {
        String text = raw.replace('’', '\'').replace('‘', '\'').replace('“', '"').replace('”', '"')
                .toLowerCase(Locale.ROOT);
        if (dropPunct) {
            text = PUNCT.matcher(text).replaceAll("");
        }
        text = SPACES.matcher(text).replaceAll(" ");
        int start = text.startsWith(" ") ? 1 : 0;
        int end = text.length();
        while (end > start && TRAILING.indexOf(text.charAt(end - 1)) >= 0) {
            end--;
        }
        // Đáp án chỉ gồm dấu câu (sửa "," thành ";") giữ nguyên dấu, không thành rỗng.
        return end > start ? text.substring(start, end) : text.strip();
    }

    /** Số từ của chuỗi đã chuẩn hóa. */
    public static int wordCount(String normalized) {
        return normalized.isEmpty() ? 0 : normalized.split(" ").length;
    }

    static boolean matches(JsonNode given, JsonNode accepted) {
        return matches(given, accepted, false, null);
    }

    static boolean matches(JsonNode given, JsonNode accepted, boolean dropPunct, Long maxWords) {
        if (given == null || !given.isTextual() || given.asText().length() > MAX_CHARS) {
            return false;
        }
        String normalized = normalize(given.asText(), dropPunct);
        if (maxWords != null && wordCount(normalized) > maxWords) {
            return false;
        }
        return matchingAnswer(normalized, accepted, dropPunct) != null;
    }

    /** Trả câu mẫu gốc để hiển thị sau khi chấm. */
    public static String matchingAnswer(String normalized, JsonNode accepted, boolean dropPunct) {
        if (accepted == null || normalized.isEmpty()) {
            return null;
        }
        for (JsonNode answer : accepted) {
            if (answer.isTextual() && normalized.equals(normalize(answer.asText(), dropPunct))) {
                return answer.asText();
            }
        }
        return null;
    }
}
