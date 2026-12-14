package com.pps.smartenglish.exercise.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.exercise.domain.GapFillVariant;
import com.pps.smartenglish.exercise.domain.QuestionType;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import org.springframework.stereotype.Component;

/**
 * Điền chỗ trống (D-202). Cách A: payload {text?, gaps[], bank?, scoring?}, key {gaps:{id:{accepted}|{option}}}.
 * Cách B (payload có slot): payload {slot, mode, options?, maxWords?, description?}, key {accepted} hoặc {option}.
 * Với B, slot và hộp từ chỉ kiểm chéo được với layout của nhóm ở GroupLayoutCheck.
 */
@Component
class GapFillValidator implements QuestionValidator {

    static final Set<String> MODES = Set.of("TYPE", "SELECT", "BANK");
    private static final int OPTIONS_MIN = 2;
    private static final int OPTIONS_MAX = 10;
    private static final int LABEL_MAX = 100;

    @Override
    public QuestionType type() {
        return QuestionType.GAP_FILL;
    }

    @Override
    public void validate(QuestionDraft d, Set<String> grammarCodes) {
        GapFillVariant variant = null;
        if (d.variant() != null && (variant = GapFillVariant.fromCode(d.variant())) == null) {
            throw JsonRules.bad("variant", "Biến thể không hợp lệ cho dạng Điền chỗ trống");
        }
        if (d.payload() == null || !d.payload().isObject()) {
            throw JsonRules.bad("payload", "Phải là một object");
        }
        boolean slotted = d.payload().has("slot");
        if (variant != null && slotted && variant.gapsOnly()) {
            throw JsonRules.bad("payload.slot", "Biến thể " + variant.label() + " không đặt chỗ trống trong bố cục nhóm");
        }
        if (variant != null && !slotted && variant.slotOnly()) {
            throw JsonRules.bad("payload.slot", "Biến thể " + variant.label() + " cần chỗ trống trong bố cục nhóm (slot)");
        }
        boolean dropPunct = variant == GapFillVariant.DICTATION;
        if (slotted) {
            slotted(d, variant, dropPunct);
        } else {
            inline(d, dropPunct);
            if (variant == GapFillVariant.DICTATION) {
                dictation(d.payload());
            }
        }
    }

    // ---- Cách A ----

    /** Chép chính tả: một chỗ trống gõ chữ (đã qua inline nên gaps hợp lệ). */
    private static void dictation(JsonNode payload) {
        JsonNode gaps = payload.get("gaps");
        if (gaps.size() != 1 || !"TYPE".equals(gaps.get(0).path("mode").asText())) {
            throw JsonRules.bad("payload.gaps", "Chép chính tả chỉ có một chỗ trống gõ chữ");
        }
    }

    private static void inline(QuestionDraft d, boolean dropPunct) {
        JsonNode payload = JsonRules.object(d.payload(), "payload", Set.of("text", "gaps", "bank", "scoring"));
        JsonRules.scoring(payload);
        JsonNode gapArr = JsonRules.boundedArray(payload, "gaps", "payload", 1);
        Map<String, JsonNode> gaps = new HashMap<>();
        Map<String, Set<String>> selectIds = new HashMap<>();
        for (int i = 0; i < gapArr.size(); i++) {
            String at = "payload.gaps[" + i + "]";
            JsonNode g = JsonRules.object(gapArr.get(i), at, Set.of("id", "mode", "maxWords", "options", "label"));
            String id = id(g, at);
            if (gaps.put(id, g) != null) {
                throw JsonRules.bad(at + ".id", "Bị lặp");
            }
            mode(g, at);
            label(g, at);
            selectIds.put(id, options(g, at));
        }
        checkText(payload, gaps.keySet());
        boolean usesBank = gaps.values().stream().anyMatch(g -> "BANK".equals(g.get("mode").asText()));
        Set<String> bankIds = bank(payload, usesBank);
        boolean reuse = payload.path("bank").path("reuse").asBoolean(false);

        JsonNode answers = JsonRules.object(d.answerKey(), "answerKey", Set.of("gaps")).get("gaps");
        if (answers == null || !answers.isObject() || !JsonRules.fieldNames(answers).equals(gaps.keySet())) {
            throw JsonRules.bad("answerKey.gaps", "Phải có đáp án cho đúng từng chỗ trống trong payload.gaps");
        }
        Set<String> usedWords = new HashSet<>();
        for (var e : answers.properties()) {
            String at = "answerKey.gaps." + e.getKey();
            JsonNode gap = gaps.get(e.getKey());
            String mode = gap.get("mode").asText();
            String option = answer(e.getValue(), at, mode, dropPunct, gap.has("maxWords") ? maxWords(gap, "payload.gaps") : Integer.MAX_VALUE,
                    "BANK".equals(mode) ? bankIds : selectIds.get(e.getKey()));
            if ("BANK".equals(mode) && !usedWords.add(option.toLowerCase(Locale.ROOT)) && !reuse) {
                throw JsonRules.bad(at, "Từ này đã dùng ở chỗ trống khác; bật reuse nếu cho dùng lại");
            }
        }
    }

    /** Có text thì mỗi {id} trong text phải là một chỗ trống và ngược lại; không có text thì đúng một chỗ trống id "1". */
    private static void checkText(JsonNode payload, Set<String> ids) {
        if (!payload.has("text")) {
            if (!ids.equals(Set.of("1"))) {
                throw JsonRules.bad("payload.gaps", "Không có text thì chỉ có đúng một chỗ trống, id \"1\"");
            }
            return;
        }
        Set<String> placeholders = new LinkedHashSet<>();
        Matcher m = LayoutIndex.PLACEHOLDER.matcher(JsonRules.text(payload, "text", "payload", JsonRules.LONG_TEXT_MAX));
        while (m.find()) {
            placeholders.add(m.group(1));
        }
        if (!placeholders.equals(ids)) {
            throw JsonRules.bad("payload.text", "Mỗi chỗ trống {id} trong text phải có trong gaps và ngược lại");
        }
    }

    /** bank {words:[{id,text}], reuse?}: bắt buộc khi có chỗ trống BANK, cấm khi không có; trả tập id từ nguyên văn. */
    private static Set<String> bank(JsonNode payload, boolean required) {
        if (!payload.has("bank")) {
            if (required) {
                throw JsonRules.bad("payload.bank", "Chỗ trống chọn từ hộp cần hộp từ");
            }
            return Set.of();
        }
        if (!required) {
            throw JsonRules.bad("payload.bank", "Chỉ có hộp từ khi có chỗ trống chọn từ hộp");
        }
        JsonNode bank = JsonRules.object(payload.get("bank"), "payload.bank", Set.of("words", "reuse"));
        if (bank.has("reuse") && !bank.get("reuse").isBoolean()) {
            throw JsonRules.bad("payload.bank.reuse", "Phải là true hoặc false");
        }
        JsonNode words = JsonRules.boundedArray(bank, "words", "payload.bank", 1);
        Set<String> ids = new HashSet<>();
        Set<String> lower = new HashSet<>(); // id chỉ khác hoa thường dễ nhầm khi soạn nên vẫn bị chặn
        Set<String> texts = new HashSet<>();
        for (int i = 0; i < words.size(); i++) {
            String at = "payload.bank.words[" + i + "]";
            JsonNode w = JsonRules.object(words.get(i), at, Set.of("id", "text"));
            String id = id(w, at);
            if (!lower.add(id.toLowerCase(Locale.ROOT))) {
                throw JsonRules.bad(at + ".id", "Bị lặp");
            }
            ids.add(id);
            if (!texts.add(JsonRules.text(w, "text", at, JsonRules.TEXT_MAX).strip().toLowerCase(Locale.ROOT))) {
                throw JsonRules.bad(at + ".text", "Từ bị lặp trong hộp từ");
            }
        }
        return ids;
    }

    // ---- Cách B ----

    private static void slotted(QuestionDraft d, GapFillVariant variant, boolean dropPunct) {
        boolean diagram = variant == GapFillVariant.DIAGRAM;
        JsonNode payload = JsonRules.object(d.payload(), "payload", Set.of("slot", "mode", "options", "maxWords", "description"));
        String slot = JsonRules.text(payload, "slot", "payload", 40);
        if (!LayoutIndex.ID.matcher(slot).matches()) {
            throw JsonRules.bad("payload.slot", "Chỉ gồm chữ, số, gạch ngang, gạch dưới");
        }
        String mode = mode(payload, "payload");
        if (diagram) {
            JsonRules.text(payload, "description", "payload", JsonRules.TEXT_MAX);
        } else if (payload.has("description")) {
            throw JsonRules.bad("payload.description", "Chỉ dùng cho biến thể Diagram label completion");
        }
        int max = payload.has("maxWords") ? maxWords(payload, "payload") : Integer.MAX_VALUE;
        Set<String> optionIds = "SELECT".equals(mode) ? options(payload, "payload") : Set.of();
        if (!"SELECT".equals(mode) && payload.has("options")) {
            throw JsonRules.bad("payload.options", "Chỉ chỗ trống chọn trong danh sách mới có options");
        }
        // BANK: id từ nằm ở layout của nhóm, GroupLayoutCheck kiểm khi lưu.
        answer(d.answerKey(), "answerKey", mode, dropPunct, max, optionIds);
    }

    // ---- dùng chung ----

    /** key một chỗ trống: TYPE {accepted}, SELECT/BANK {option}; allowed = id hợp lệ (rỗng với BANK của Cách B). Trả option (rỗng nếu TYPE). */
    private static String answer(JsonNode key, String at, String mode, boolean dropPunct, int maxWords, Set<String> allowed) {
        if ("TYPE".equals(mode)) {
            JsonNode k = JsonRules.object(key, at, Set.of("accepted"));
            JsonRules.acceptedTexts(JsonRules.boundedArray(k, "accepted", at, 1), at + ".accepted", dropPunct, maxWords);
            return "";
        }
        JsonNode k = JsonRules.object(key, at, Set.of("option"));
        String option = JsonRules.text(k, "option", at, JsonRules.TEXT_MAX);
        if (!allowed.isEmpty() && !allowed.contains(option)) {
            throw JsonRules.bad(at + ".option", "Phải là một id trong danh sách lựa chọn");
        }
        return option;
    }

    private static String id(JsonNode o, String at) {
        String v = JsonRules.text(o, "id", at, 40);
        if (!LayoutIndex.ID.matcher(v).matches()) {
            throw JsonRules.bad(at + ".id", "Chỉ gồm chữ, số, gạch ngang, gạch dưới");
        }
        return v;
    }

    private static String mode(JsonNode o, String at) {
        String mode = JsonRules.text(o, "mode", at, 10);
        if (!MODES.contains(mode)) {
            throw JsonRules.bad(at + ".mode", "Chỉ nhận TYPE, SELECT hoặc BANK");
        }
        boolean wrongTypeField = !"TYPE".equals(mode) && o.has("maxWords");
        if (wrongTypeField) {
            throw JsonRules.bad(at + ".maxWords", "Chỉ chỗ trống gõ chữ mới có maxWords");
        }
        return mode;
    }

    private static void label(JsonNode g, String at) {
        if (g.has("label")) {
            JsonNode l = g.get("label");
            if (!l.isTextual() || l.asText().isBlank() || l.asText().length() > LABEL_MAX) {
                throw JsonRules.bad(at + ".label", "Tên chỗ trống phải là chữ không rỗng, tối đa " + LABEL_MAX + " ký tự");
            }
        }
    }

    private static int maxWords(JsonNode o, String at) {
        int max = JsonRules.integer(o, "maxWords", at);
        if (max < 1) {
            throw JsonRules.bad(at + ".maxWords", "Phải từ 1 trở lên");
        }
        return max;
    }

    /** options của chỗ trống SELECT: 2–10 phần tử {id,text}, id duy nhất không phân biệt hoa thường (tránh nhầm khi soạn). Trả id nguyên văn. */
    private static Set<String> options(JsonNode owner, String at) {
        if (!"SELECT".equals(owner.path("mode").asText())) {
            if (owner.has("options")) {
                throw JsonRules.bad(at + ".options", "Chỉ chỗ trống chọn trong danh sách mới có options");
            }
            return Set.of();
        }
        JsonNode arr = JsonRules.array(owner, "options", at, OPTIONS_MIN);
        if (arr.size() > OPTIONS_MAX) {
            throw JsonRules.bad(at + ".options", "Tối đa " + OPTIONS_MAX + " lựa chọn");
        }
        Set<String> ids = new HashSet<>();
        Set<String> lower = new HashSet<>();
        for (int i = 0; i < arr.size(); i++) {
            String ofAt = at + ".options[" + i + "]";
            JsonNode o = JsonRules.object(arr.get(i), ofAt, Set.of("id", "text"));
            String id = id(o, ofAt);
            if (!lower.add(id.toLowerCase(Locale.ROOT))) {
                throw JsonRules.bad(ofAt + ".id", "Bị lặp");
            }
            ids.add(id);
            JsonRules.text(o, "text", ofAt, JsonRules.TEXT_MAX);
        }
        return ids;
    }
}
