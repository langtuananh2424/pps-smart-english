package com.pps.smartenglish.exercise.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.exercise.grading.TextMatch;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Set;

/** Các phép kiểm JSON dùng chung của validator; luôn ném 400 kèm tên trường (vd. "payload.left[1].id"). */
final class JsonRules {

    /** D-138: trần chung cho payload kiểu mới (hằng số có tên, không cấu hình hóa). Chuỗi bằng giới hạn lựa chọn ở CmsQuestionService. */
    static final int TEXT_MAX = 500;
    static final int LIST_MAX = 100;
    static final int LONG_TEXT_MAX = 5000;

    private JsonRules() {}

    static ApiException bad(String field, String code, Object... args) {
        return ApiException.invalid(field, code, args);
    }

    /** Phải là object và chỉ có các trường cho phép: trường lạ là 400 (whitelist, không blacklist). */
    static JsonNode object(JsonNode n, String field, Set<String> allowed) {
        if (n == null || !n.isObject()) {
            throw bad(field, "question_object");
        }
        for (Iterator<String> it = n.fieldNames(); it.hasNext();) {
            String name = it.next();
            if (!allowed.contains(name)) {
                throw bad(field + "." + name, "question_field_not_allowed");
            }
        }
        return n;
    }

    static String text(JsonNode obj, String name, String field) {
        JsonNode v = obj.get(name);
        if (v == null || !v.isTextual() || v.asText().isBlank()) {
            throw bad(field + "." + name, "question_string_required");
        }
        return v.asText();
    }

    /** Như text nhưng giới hạn độ dài. */
    static String text(JsonNode obj, String name, String field, int maxLen) {
        String t = text(obj, name, field);
        if (t.length() > maxLen) {
            throw bad(field + "." + name, "text_too_long", maxLen);
        }
        return t;
    }

    static JsonNode array(JsonNode obj, String name, String field, int min) {
        JsonNode v = obj.get(name);
        if (v == null || !v.isArray() || v.size() < min) {
            throw bad(field + "." + name, min <= 1 ? "question_array_required" : "question_array_min", min);
        }
        return v;
    }

    /** Như array nhưng tối đa LIST_MAX phần tử. */
    static JsonNode boundedArray(JsonNode obj, String name, String field, int min) {
        JsonNode v = array(obj, name, field, min);
        if (v.size() > LIST_MAX) {
            throw bad(field + "." + name, "question_items_limit", LIST_MAX);
        }
        return v;
    }

    static int integer(JsonNode obj, String name, String field) {
        JsonNode v = obj.get(name);
        if (v == null || !v.isIntegralNumber() || !v.canConvertToInt()) {
            throw bad(field + "." + name, "question_integer_required");
        }
        return v.asInt();
    }

    /** Mảng chuỗi không rỗng; unique = true thì không được lặp. */
    static Set<String> texts(JsonNode arr, String field, boolean unique) {
        Set<String> out = new LinkedHashSet<>();
        for (int i = 0; i < arr.size(); i++) {
            JsonNode t = arr.get(i);
            if (!t.isTextual() || t.asText().isBlank()) {
                throw bad(field + "[" + i + "]", "question_string_nonblank");
            }
            if (t.asText().length() > TEXT_MAX) {
                throw bad(field + "[" + i + "]", "text_too_long", TEXT_MAX);
            }
            if (!out.add(t.asText()) && unique) {
                throw bad(field + "[" + i + "]", "question_duplicated");
            }
        }
        return out;
    }

    static void acceptedTexts(JsonNode arr, String field) {
        acceptedTexts(arr, field, false, Integer.MAX_VALUE);
    }

    static void acceptedTexts(JsonNode arr, String field, boolean dropPunct, int maxWords) {
        for (String answer : texts(arr, field, false)) {
            String normalized = TextMatch.normalize(answer, dropPunct);
            if (normalized.isEmpty()) {
                throw bad(field, "question_answer_blank", answer);
            }
            if (TextMatch.wordCount(normalized) > maxWords) {
                throw bad(field, "question_answer_words", answer, maxWords);
            }
        }
    }

    /** Mảng {id, text}: trả tập id (không lặp). */
    static Set<String> idTextList(JsonNode obj, String name, String field, int min) {
        JsonNode arr = boundedArray(obj, name, field, min);
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < arr.size(); i++) {
            String at = field + "." + name + "[" + i + "]";
            JsonNode item = object(arr.get(i), at, Set.of("id", "text"));
            if (!ids.add(text(item, "id", at, TEXT_MAX))) {
                throw bad(at + ".id", "question_duplicated");
            }
            text(item, "text", at, TEXT_MAX);
        }
        return ids;
    }

    /** payload.scoring tùy chọn: chỉ PARTIAL hoặc ALL (D-140). */
    static void scoring(JsonNode payload) {
        if (payload.has("scoring") && !Set.of("PARTIAL", "ALL").contains(payload.get("scoring").asText())) {
            throw bad("payload.scoring", "question_scoring");
        }
    }

    static void requireNone(JsonNode n, String field, String code) {
        if (n != null) {
            throw bad(field, code);
        }
    }

    static Set<String> fieldNames(JsonNode obj) {
        Set<String> names = new HashSet<>();
        obj.fieldNames().forEachRemaining(names::add);
        return names;
    }
}
