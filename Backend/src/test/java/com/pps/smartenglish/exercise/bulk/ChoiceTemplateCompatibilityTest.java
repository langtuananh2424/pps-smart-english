package com.pps.smartenglish.exercise.bulk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pps.smartenglish.exercise.dto.CmsQuestionDtos.CreateQuestion;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

class ChoiceTemplateCompatibilityTest {

    private static final List<String> ONE_HEADER = List.of("Đề", "Lựa chọn A", "Lựa chọn B", "Đáp án đúng");
    private static final List<String> ONE_ROW = List.of("Choose a word.", "And", "But", "B");
    private static final ImportProperties PROPS = new ImportProperties(200_000, 24, 200_000, 400_000, 0.01, 100);
    private final TemplateRegistry registry = new TemplateRegistry(List.of(
            new ChoiceTemplates.Mcq(), new NewTypeTemplates.Multi(), new NewTypeTemplates.TrueFalse()));

    @Test
    void legacySheetNamesAndRenamedSheetsWithLegacyMarkersConvertToStandardRequests() throws IOException {
        try (var workbook = new XSSFWorkbook(); var output = new ByteArrayOutputStream()) {
            sheet(workbook, "Trắc nghiệm", null, ONE_HEADER, ONE_ROW);
            sheet(workbook, "Trắc nghiệm thường", null, ONE_HEADER, ONE_ROW);
            sheet(workbook, "Trắc nghiệm từ nối", null, ONE_HEADER, ONE_ROW);
            sheet(workbook, "Đổi tên câu nối", "pps:type=CONNECTIVE_MCQ;v=2", ONE_HEADER, ONE_ROW);
            sheet(workbook, "Đổi tên câu chọn", "pps:type=MCQ;v=1", ONE_HEADER, ONE_ROW);
            sheet(workbook, "Chọn nhiều đáp án", "pps:type=CHOICE_MULTI;v=2",
                    List.of("Đề", "Lựa chọn A", "Lựa chọn B", "Lựa chọn C", "Đáp án đúng", "Cách chấm"),
                    List.of("Choose two.", "One", "Two", "Three", "A,C", "Cả câu"));
            sheet(workbook, "Đúng Sai", null, List.of("Đề", "Bộ lựa chọn", "Đáp án"), List.of("A statement.", "TF", "F"));
            sheet(workbook, "Đổi tên TFNG", "pps:type=IELTS_TFNG;v=2", List.of("Đề", "Đáp án"), List.of("The city is old.", "NG"));
            sheet(workbook, "Yes - No - Not Given", "pps:type=IELTS_YNNG;v=2", List.of("Đề", "Đáp án"), List.of("The author agrees.", "Y"));
            workbook.write(output);

            var parsed = new ExcelSource(output.toByteArray(), registry, PROPS).read();
            assertEquals(9, parsed.rows().size());
            assertEquals(9, parsed.warnings().size());
            List<CreateQuestion> questions = parsed.rows().stream().map(ChoiceTemplateCompatibilityTest::request).toList();
            for (int i = 0; i <= 4; i++) {
                assertEquals("CHOICE_ONE", questions.get(i).type());
                assertEquals(i == 2 || i == 3 ? List.of("CONNECTIVE") : List.of(), questions.get(i).topicTags());
            }
            assertEquals("CHOICE_MANY", questions.get(5).type());
            assertEquals("ALL", questions.get(5).payload().path("scoring").asText());
            for (int i = 6; i <= 8; i++) {
                assertEquals("TRUE_FALSE", questions.get(i).type());
                assertEquals(List.of("TF", "TFNG", "YNNG").get(i - 6), questions.get(i).variant());
                assertEquals(List.of("FALSE", "NOT_GIVEN", "YES").get(i - 6), questions.get(i).answerKey().path("value").asText());
            }
        }
    }

    @Test
    void templatesReadTopicTagsAndPickAndRejectAnUnknownVariant() {
        var one = registry.resolveCode("CHOICE_ONE").orElseThrow().template();
        var choice = one.toRequest(new RowCells().put("Đề", "Choose a word.").put("Lựa chọn A", "And")
                .put("Lựa chọn B", "But").put("Đáp án đúng", "B").put("Thẻ chủ đề", "Từ nối, Ngữ pháp"));
        assertEquals(List.of("CONNECTIVE", "GRAMMAR"), choice.topicTags());
        assertNull(choice.payload());
        var many = registry.resolveCode("CHOICE_MANY").orElseThrow().template();
        var draft = many.toRequest(new RowCells().put("Đề", "Choose two.").put("Lựa chọn A", "One")
                .put("Lựa chọn B", "Two").put("Lựa chọn C", "Three").put("Đáp án đúng", "A,C").put("Số đáp án cần chọn", "2"));
        assertEquals(2, draft.payload().path("pick").asInt());
        var tf = registry.resolveCode("TRUE_FALSE").orElseThrow().template();
        assertThrows(RowException.class, () -> tf.toRequest(new RowCells().put("Đề", "A statement.")
                .put("Biến thể", "UNKNOWN").put("Đáp án", "TRUE")));
    }

    @Test
    void newerUnknownMarkerReportsARowErrorEvenWhenTheSheetNameWouldMatch() throws IOException {
        try (var workbook = new XSSFWorkbook(); var output = new ByteArrayOutputStream()) {
            sheet(workbook, "Trắc nghiệm một đáp án", "pps:type=CHOICE_ONE;v=4", ONE_HEADER, ONE_ROW);
            workbook.write(output);
            var row = new ExcelSource(output.toByteArray(), registry, PROPS).read().rows().getFirst();
            assertEquals(2, row.line());
            assertNull(row.template());
            assertTrue(row.error().contains("phiên bản"));
        }
    }

    private static CreateQuestion request(ImportSource.SourceRow row) {
        assertNull(row.error());
        var cells = new RowCells(row.legacyVariant(), row.legacyTopicTag());
        row.cells().forEach(cells::put);
        return row.template().toRequest(cells);
    }

    private static void sheet(XSSFWorkbook workbook, String name, String marker, List<String> header, List<String> data) {
        var sheet = workbook.createSheet(name);
        var titles = sheet.createRow(0);
        for (int i = 0; i < header.size(); i++) {
            titles.createCell(i).setCellValue(header.get(i));
        }
        if (marker != null) {
            titles.createCell(SheetMarker.COLUMN).setCellValue(marker);
        }
        var row = sheet.createRow(1);
        for (int i = 0; i < data.size(); i++) {
            row.createCell(i).setCellValue(data.get(i));
        }
    }
}
