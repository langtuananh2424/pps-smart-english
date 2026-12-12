package com.pps.smartenglish.exercise.bulk;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.exercise.dto.BankPackage.ChoiceItem;
import java.util.List;

/**
 * Câu đang lưu ở dạng template đọc được khi xuất Excel. Lựa chọn có ảnh đúng dạng CMS (một ảnh đầu, sau là chữ thường) đã tách sẵn
 * thành image + content; lựa chọn HTML khác giữ nguyên contentHtml.
 */
public record ExportQuestion(String type, String variant, String prompt, String promptHtml, JsonNode payload, JsonNode answerKey,
                             List<ChoiceItem> choices) {

    public List<ChoiceItem> choiceList() {
        return choices == null ? List.of() : choices;
    }
}
