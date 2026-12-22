package com.pps.smartenglish.ai.dto;

import java.util.List;

/**
 * Output cấu trúc của reflex-clip-write.md (D-248, bước 1 Clip phản xạ): mỗi câu một mức đúng ý RIGHT, PARTIAL hoặc WRONG, có lỗi ngữ pháp
 * hay từ vựng nặng không, một câu nhận xét, và bản sửa (chỉ khi được yêu cầu). Đủ mọi id.
 */
public record ReflexClipWriteGrades(List<Item> items) {

    public record Item(long id, String level, boolean seriousError, String note, String correction) {}
}
