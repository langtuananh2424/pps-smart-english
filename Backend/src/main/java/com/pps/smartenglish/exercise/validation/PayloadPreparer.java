package com.pps.smartenglish.exercise.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.exercise.domain.QuestionType;
import java.util.List;

/**
 * Strategy điền giá trị mặc định vào payload người soạn gửi lên, chạy trước validator (soạn tay, nhập Excel và gói JSON dùng chung).
 * Chỉ điền hoặc chuẩn hóa; dữ liệu sai để nguyên cho validator báo đúng trường.
 */
public interface PayloadPreparer {

    QuestionType type();

    /** payload đã chuẩn hóa rỗng về null; trả payload mới (không sửa tại chỗ). */
    JsonNode prepare(JsonNode payload);

    /** Nhiều payload một lượt (nhập hàng loạt): dạng tra từ điển ghi đè để đọc từ điển một lần thay vì mỗi câu. Cùng thứ tự, cùng số phần tử. */
    default List<JsonNode> prepareAll(List<JsonNode> payloads) {
        return payloads.stream().map(this::prepare).toList();
    }
}
