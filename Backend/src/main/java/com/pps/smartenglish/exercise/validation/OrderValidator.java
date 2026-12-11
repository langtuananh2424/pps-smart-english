package com.pps.smartenglish.exercise.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.exercise.grading.TextMatch;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Sắp xếp (D-202): payload {units:[{id,text}] (2..30 khối, id không lặp), join: SPACE|NONE}; key {accepted:[1..10 chuỗi]}.
 * NONE: mỗi khối đúng một ký tự. Mỗi chuỗi accepted phải ghép được từ đúng các khối (so tập chữ: SPACE theo từ, NONE theo ký tự),
 * dùng đúng chuẩn hóa của grader. Tổng chữ các khối và mỗi accepted không quá TextMatch.MAX_CHARS.
 */
@Component
class OrderValidator implements QuestionValidator {

    private static final int ACCEPTED_MAX = 10;

    @Override
    public QuestionType type() {
        return QuestionType.ORDER;
    }

    @Override
    public void validate(QuestionDraft d, Set<String> grammarCodes) {
        JsonNode payload = JsonRules.object(d.payload(), "payload", Set.of("units", "join"));
        String join = JsonRules.text(payload, "join", "payload");
        if (!"SPACE".equals(join) && !"NONE".equals(join)) {
            throw JsonRules.bad("payload.join", "Chỉ nhận SPACE hoặc NONE");
        }
        boolean none = "NONE".equals(join);
        JsonNode units = JsonRules.array(payload, "units", "payload", 2);
        if (units.size() > QuestionType.MAX_ORDER_UNITS) {
            throw JsonRules.bad("payload.units", "Tối đa " + QuestionType.MAX_ORDER_UNITS + " khối");
        }
        Set<String> ids = new HashSet<>();
        List<String> texts = new ArrayList<>();
        int total = 0;
        for (int i = 0; i < units.size(); i++) {
            String at = "payload.units[" + i + "]";
            JsonNode u = JsonRules.object(units.get(i), at, Set.of("id", "text"));
            if (!ids.add(JsonRules.text(u, "id", at, 20))) {
                throw JsonRules.bad(at + ".id", "Bị lặp");
            }
            String text = JsonRules.text(u, "text", at, JsonRules.TEXT_MAX);
            if (none) {
                if (text.codePointCount(0, text.length()) != 1) {
                    throw JsonRules.bad(at + ".text", "Phải đúng một ký tự");
                }
            }
            texts.add(text);
            total += text.length() + 1;
        }
        if (total - 1 > TextMatch.MAX_CHARS) {
            throw JsonRules.bad("payload.units", "Tổng độ dài các khối tối đa " + TextMatch.MAX_CHARS + " ký tự");
        }
        JsonNode key = JsonRules.object(d.answerKey(), "answerKey", Set.of("accepted"));
        JsonNode accepted = JsonRules.array(key, "accepted", "answerKey", 1);
        if (accepted.size() > ACCEPTED_MAX) {
            throw JsonRules.bad("answerKey.accepted", "Tối đa " + ACCEPTED_MAX + " chuỗi");
        }
        JsonRules.acceptedTexts(accepted, "answerKey.accepted");
        for (int i = 0; i < accepted.size(); i++) {
            String a = accepted.get(i).asText();
            if (a.length() > TextMatch.MAX_CHARS) {
                throw JsonRules.bad("answerKey.accepted[" + i + "]", "Tối đa " + TextMatch.MAX_CHARS + " ký tự");
            }
            if (!arrangeable(texts, a, none)) {
                throw JsonRules.bad("answerKey.accepted[" + i + "]", "Phải gồm đúng các " + (none ? "chữ cái" : "từ") + " của payload.units");
            }
        }
    }

    /**
     * Có thứ tự khối nào ghép ra đúng đáp án (theo TextMatch của grader) không: dò từ đầu đáp án đã chuẩn hóa, mỗi bước chọn một khối
     * khớp tại vị trí hiện tại (quay lui khi nhiều khối cùng tiền tố). Khối cuối được bỏ dấu câu cuối như grader; khối toàn dấu câu thừa
     * ở cuối cũng bị grader bỏ.
     */
    private static boolean arrangeable(List<String> texts, String accepted, boolean none) {
        List<String> left = new ArrayList<>();
        texts.forEach(t -> left.add(fold(t)));
        return tile(TextMatch.normalize(accepted, false), 0, left, none);
    }

    /** Như TextMatch.normalize nhưng giữ dấu câu cuối: khối đứng giữa câu giữ nguyên dấu của nó. */
    private static String fold(String t) {
        return t.replace('’', '\'').replace('‘', '\'').replace('“', '"').replace('”', '"').toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").strip();
    }

    private static boolean tile(String target, int pos, List<String> left, boolean none) {
        if (left.stream().allMatch(t -> t.matches("[\\s.,!?;:]*")) && pos >= target.length()) {
            return true;
        }
        Set<String> tried = new HashSet<>();
        for (int i = 0; i < left.size(); i++) {
            String t = left.get(i).strip();
            if (t.isEmpty() || !tried.add(t)) {
                continue;
            }
            List<String> rest = new ArrayList<>(left);
            rest.remove(i);
            int end = pos + t.length();
            boolean fits = target.startsWith(t, pos);
            // khối cuối: dấu câu cuối của khối bị chuẩn hóa bỏ nên so phần còn lại của đáp án với khối đã bỏ dấu cuối
            boolean lastFits = rest.isEmpty() && target.substring(pos).equals(TextMatch.normalize(t, false));
            if (lastFits) {
                return true;
            }
            if (fits && (none || end >= target.length() || target.charAt(end) == ' ')) {
                if (tile(target, none || end >= target.length() ? end : end + 1, rest, none)) {
                    return true;
                }
            }
        }
        return false;
    }
}
