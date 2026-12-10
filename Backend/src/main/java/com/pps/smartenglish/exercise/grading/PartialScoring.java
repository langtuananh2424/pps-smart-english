package com.pps.smartenglish.exercise.grading;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.Set;
import java.util.function.Function;

/** Điểm lẻ mặc định PARTIAL, có thể chọn ALL cho dạng hỗ trợ payload.scoring (D-202). */
final class PartialScoring {

    private PartialScoring() {}

    static boolean isAll(JsonNode payload) {
        return payload != null && "ALL".equals(payload.path("scoring").asText());
    }

    static BigDecimal credit(Set<?> expected, Set<?> given) {
        int hits = (int) given.stream().filter(expected::contains).count();
        return ratio(hits, expected.size(), given.size());
    }

    /** ALL: 1 khi khớp hết. PARTIAL: số mục đúng ÷ max(số mục của key, số mục đã trả lời), nên khóa thừa không cộng điểm. */
    static BigDecimal credit(JsonNode payload, JsonNode expected, JsonNode given, Function<JsonNode, String> norm, boolean fullMatch) {
        if (isAll(payload)) {
            return Credit.of(fullMatch);
        }
        if (!expected.isObject() || !given.isObject() || expected.isEmpty()) {
            return Credit.ZERO;
        }
        int hits = 0;
        for (var e : expected.properties()) {
            String want = norm.apply(e.getValue());
            if (want != null && want.equals(norm.apply(given.get(e.getKey())))) {
                hits++;
            }
        }
        return ratio(hits, expected.size(), given.size());
    }

    /** Điểm theo số phần đúng khi bên gọi tự so từng phần (vd chữ gõ qua TextMatch); cùng luật ALL/PARTIAL ở trên. */
    static BigDecimal credit(JsonNode payload, int hits, int expectedSize, int givenSize) {
        if (isAll(payload)) {
            return Credit.of(hits == expectedSize && givenSize == expectedSize);
        }
        return ratio(hits, expectedSize, givenSize);
    }

    private static BigDecimal ratio(int hits, int expectedSize, int givenSize) {
        return Credit.ratio(hits, Math.max(expectedSize, givenSize));
    }
}
