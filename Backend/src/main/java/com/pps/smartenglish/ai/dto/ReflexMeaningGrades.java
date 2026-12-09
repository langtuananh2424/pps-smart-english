package com.pps.smartenglish.ai.dto;

import java.util.List;

/** Output cấu trúc của reflex-meaning.md (D-198): mỗi câu một mức RIGHT, PARTIAL hoặc WRONG kèm một câu nhận xét; đủ mọi id. */
public record ReflexMeaningGrades(List<Item> items) {

    public record Item(long id, String level, String note) {}
}
