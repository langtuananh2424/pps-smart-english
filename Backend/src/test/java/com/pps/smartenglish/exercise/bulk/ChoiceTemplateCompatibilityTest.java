package com.pps.smartenglish.exercise.bulk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

class ChoiceTemplateCompatibilityTest {

    private static final List<String> ONE_HEADER = List.of("Đề", "Lựa chọn A", "Lựa chọn B", "Đáp án đúng");
    private static final List<String> ONE_ROW = List.of("Choose a word.", "And", "But", "B");
    private static final ImportProperties PROPS = new ImportProperties(200_000, 24, 200_000, 400_000, 0.01, 100, 200, 4_194_304);
    private final TemplateRegistry registry = new TemplateRegistry(List.of(
            new ChoiceTemplates.Mcq(), new NewTypeTemplates.Multi(), new NewTypeTemplates.TrueFalse()));

    @Test
    void legacySheetNamesAreSkippedAndLegacyMarkersAreRejectedWithoutErrors() throws IOException {
        try (var workbook = new XSSFWorkbook(); var output = new ByteArrayOutputStream()) {
            sheet(workbook, "Trắc nghiệm", null, ONE_HEADER, ONE_ROW);
            sheet(workbook, "Trắc nghiệm một đáp án", null, ONE_HEADER, ONE_ROW); // nhãn chuẩn nhưng thiếu mã dạng
            sheet(workbook, "Đổi tên câu nối", "pps:type=CONNECTIVE_MCQ;v=2", ONE_HEADER, ONE_ROW);
            sheet(workbook, "Đổi tên câu chọn", "pps:type=CHOICE_ONE;v=1", ONE_HEADER, ONE_ROW);
            sheet(workbook, "Đổi tên TFNG", "pps:type=IELTS_TFNG;v=2", List.of("Đề", "Đáp án"), List.of("The city is old.", "NG"));
            workbook.write(output);

            var parsed = read(output.toByteArray());
            assertEquals(2, parsed.warnings().size()); // hai sheet không mã bị bỏ qua
            assertEquals(3, parsed.rows().size());
            for (var row : parsed.rows()) {
                assertNull(row.template());
                assertEquals("import_marker_invalid", row.error().code());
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
            sheet(workbook, "Trắc nghiệm một đáp án", "pps:type=CHOICE_ONE;v=5", ONE_HEADER, ONE_ROW);
            workbook.write(output);
            var row = read(output.toByteArray()).rows().getFirst();
            assertEquals(2, row.line());
            assertNull(row.template());
            assertEquals("import_marker_invalid", row.error().code());
        }
    }

    private ImportSource.Parsed read(byte[] data) {
        return OfficeImportFile.read(data, PROPS, (pkg, word) -> new ExcelSource(pkg, registry, PROPS).read());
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
