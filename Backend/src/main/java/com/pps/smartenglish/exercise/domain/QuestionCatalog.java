package com.pps.smartenglish.exercise.domain;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Danh mục dạng câu cho web (D-193): dựng JSON từ enum để web không phải giữ bảng nhãn riêng. Ba cờ phụ thuộc bean
 * (tự chấm, file mẫu, dán nhanh) nên do bên gọi truyền vào; test backend so tệp sinh ra với kết quả này.
 */
public final class QuestionCatalog {

    private static final ObjectMapper JSON = new ObjectMapper();

    private QuestionCatalog() {}

    /** family và layout chỉ có ở biến thể GAP_FILL và MATCH (họ thống kê, bố cục nhóm của Cách B). */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private record Variant(String code, String label, List<String> values, String family, String layout) {}

    private static String variants(QuestionType type) {
        List<Variant> list = switch (type) {
            case TRUE_FALSE -> Arrays.stream(TrueFalseVariant.values()).map(v -> new Variant(v.name(), v.label(), v.options(), null, null)).toList();
            case GAP_FILL -> Arrays.stream(GapFillVariant.values()).map(v -> new Variant(v.name(), v.label(), List.of(), v.family().name(),
                    v.layout() == null ? null : v.layout().name())).toList();
            case MATCH -> Arrays.stream(MatchVariant.values()).map(v -> new Variant(v.name(), v.label(), List.of(),
                    MatchVariant.familyOf(v.name()).name(), v.layout().name())).toList();
            case SPEAKING -> Arrays.stream(SpeakingVariant.values()).map(v -> new Variant(v.name(), v.label(), List.of(), null, null)).toList();
            default -> null;
        };
        return list == null ? "" : ",\"variants\":" + jsonValue(list);
    }

    /** Mỗi mục một dòng, 2 khoảng trắng, xuống dòng cuối: diff gọn và không đổi giữa các lần sinh. */
    public static String json(Predicate<QuestionType> autoGraded, Predicate<QuestionType> importTemplate, Predicate<QuestionType> paste) {
        String families = Arrays.stream(QuestionFamily.values())
                .map(f -> "    {\"code\":" + str(f.name()) + ",\"label\":" + str(f.label()) + "}")
                .collect(Collectors.joining(",\n"));
        String types = Arrays.stream(QuestionType.values())
                .map(t -> "    {\"code\":" + str(t.name()) + ",\"label\":" + str(t.label()) + ",\"ieltsName\":" + str(t.ieltsName())
                        + ",\"family\":" + str(t.family().name()) + ",\"autoGraded\":" + autoGraded.test(t)
                        + ",\"importTemplate\":" + importTemplate.test(t) + ",\"paste\":" + paste.test(t) + variants(t) + "}")
                .collect(Collectors.joining(",\n"));
        return "{\n  \"families\": [\n" + families + "\n  ],\n  \"types\": [\n" + types + "\n  ]\n}\n";
    }

    private static String str(String s) {
        return jsonValue(s);
    }

    private static String jsonValue(Object value) {
        try {
            return JSON.writeValueAsString(value); // null -> "null"
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
