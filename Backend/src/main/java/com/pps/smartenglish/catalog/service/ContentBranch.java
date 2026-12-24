package com.pps.smartenglish.catalog.service;

import java.util.List;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;

/** Id của mọi mục trong một nhánh nội dung. Câu hỏi không liệt kê (hàng nghìn): truy qua bộ câu hỏi bằng truy vấn con. */
record ContentBranch(List<Long> courses, List<Long> levels, List<Long> topics, List<Long> lessons, List<Long> banks,
                     List<Long> flashcards) {

    /** Id serial luôn dương nên -1 làm "không có gì" để IN (...) không bao giờ rỗng. */
    private static final List<Long> NONE = List.of(-1L);

    MapSqlParameterSource params() {
        return new MapSqlParameterSource()
                .addValue("courses", orNone(courses)).addValue("levels", orNone(levels)).addValue("topics", orNone(topics))
                .addValue("lessons", orNone(lessons)).addValue("banks", orNone(banks))
                .addValue("flashcards", orNone(flashcards));
    }

    private static List<Long> orNone(List<Long> ids) {
        return ids.isEmpty() ? NONE : ids;
    }
}
