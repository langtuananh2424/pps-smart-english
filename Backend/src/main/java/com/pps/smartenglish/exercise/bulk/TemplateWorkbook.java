package com.pps.smartenglish.exercise.bulk;

import com.pps.smartenglish.shared.error.ApiException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.SpreadsheetVersion;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Ghi file Excel định dạng mới (bulk-import-spec 6.1) cho cả file mẫu và file xuất bộ: sheet Hướng dẫn, Phần, Nhóm, rồi mỗi dạng một
 * sheet (tên = nhãn chuẩn). Loại sheet và mã dạng nằm ở ô ẩn của dòng tiêu đề (SheetMarker), dòng tiêu đề in đậm.
 */
@Component
public class TemplateWorkbook {

    static final String GUIDE_SHEET = "Hướng dẫn";
    static final String PARTS_SHEET = "Phần";
    static final String GROUPS_SHEET = "Nhóm";
    private static final int MAX_CELL = SpreadsheetVersion.EXCEL2007.getMaxTextLength();

    /** Một sheet dữ liệu: cột theo thứ tự, mỗi dòng là ô theo tên cột (cột lạ được thêm vào cuối). */
    record Sheet(String name, String marker, List<String> columns, List<Map<String, String>> rows) {}

    /**
     * File mẫu: Hướng dẫn, Phần, Nhóm, rồi các dạng đã chọn theo thứ tự đưa vào; mọi dòng ví dụ nhập được ngay. P1/G1 chỉ có
     * khi có câu ví dụ trỏ tới G1, để file một dạng không tạo nhóm rỗng.
     */
    public byte[] build(List<ImportTemplate> templates) {
        List<Sheet> sheets = sampleSheets(templates);
        List<String> extra = new ArrayList<>(List.of("Mỗi dạng có 2–3 dòng ví dụ (khóa VD-…) nhập được ngay; xóa hoặc sửa trước khi nhập thật."));
        if (!sheets.getFirst().rows().isEmpty()) {
            extra.add("Sheet Phần có Phần P1, sheet Nhóm có Nhóm G1 thuộc P1; hai câu ví dụ trắc nghiệm một đáp án nằm trong G1.");
        }
        return write(guide(templates, extra), sheets);
    }

    static List<Sheet> sampleSheets(List<ImportTemplate> templates) {
        List<Sheet> typeSheets = new ArrayList<>();
        boolean grouped = false;
        for (ImportTemplate t : templates) {
            List<Map<String, String>> rows = new ArrayList<>();
            List<String> cols = t.columns();
            int n = 1;
            for (List<String> sample : t.samples()) {
                Map<String, String> row = new LinkedHashMap<>();
                for (int c = 0; c < cols.size(); c++) {
                    row.put(cols.get(c), sample.get(c));
                }
                if (row.getOrDefault(ExcelColumns.KEY, "").isEmpty()) {
                    row.put(ExcelColumns.KEY, "VD-" + t.type().name() + "-" + n);
                }
                grouped |= !row.getOrDefault(ExcelColumns.GROUP, "").isEmpty();
                n++;
                rows.add(row);
            }
            typeSheets.add(questionSheet(t, rows));
        }
        List<Sheet> sheets = new ArrayList<>();
        sheets.add(partSheet(grouped ? List.of(Map.of(ExcelColumns.G_KEY, "P1", ExcelColumns.TITLE, "Part 1",
                ExcelColumns.INSTRUCTION, "Read the text and answer the questions.",
                ExcelColumns.PASSAGE, "<p>Tom lives in a small town near the sea. Every morning he walks to work.</p>", ExcelColumns.G_ORDER, "1"))
                : List.of()));
        sheets.add(groupSheet(grouped ? List.of(Map.of(ExcelColumns.G_KEY, "G1", ExcelColumns.G_PART, "P1", ExcelColumns.TITLE, "Questions 1-2",
                ExcelColumns.INSTRUCTION, "Choose the correct answer.", ExcelColumns.G_ORDER, "1")) : List.of()));
        sheets.addAll(typeSheets);
        return sheets;
    }

    static Sheet questionSheet(ImportTemplate t, List<Map<String, String>> rows) {
        return new Sheet(TemplateRegistry.sheetName(t), SheetMarker.write(t.type()), withExtra(t.columns(), rows), rows);
    }

    static Sheet partSheet(List<Map<String, String>> rows) {
        return new Sheet(PARTS_SHEET, SheetMarker.write(SheetMarker.Section.PARTS), ExcelColumns.groupColumns(true), rows);
    }

    static Sheet groupSheet(List<Map<String, String>> rows) {
        return new Sheet(GROUPS_SHEET, SheetMarker.write(SheetMarker.Section.GROUPS), ExcelColumns.groupColumns(false), rows);
    }

    /** Lời hướng dẫn chung, ghi chú từng sheet và các dòng riêng của file (mẫu hay xuất). */
    static List<String> guide(List<ImportTemplate> templates, List<String> extra) {
        List<String> lines = new ArrayList<>();
        lines.add("# Nhập bộ câu hỏi bằng Excel");
        lines.add("Mỗi sheet một loại: Phần, Nhóm, và mỗi dạng câu một sheet. Dòng 1 là tiêu đề cột, không đổi tên cột và không xóa cột ẩn "
                + "cuối dòng 1 (mã loại sheet). Sheet không có mã (như sheet này) được bỏ qua.");
        lines.add("Thứ tự nhập: Phần, rồi Nhóm, rồi câu. Câu và nhóm trỏ tới Phần/Nhóm bằng khóa. Nhập lại cùng khóa thì cập nhật, "
                + "nội dung không đổi thì bỏ qua; câu đã có học viên làm không sửa được qua file.");
        lines.add("Media (ảnh, audio, video) tải lên thư viện trong CMS trước, rồi ghi mã M{số}.");
        lines.addAll(extra);
        lines.add("# Sheet " + PARTS_SHEET + " và " + GROUPS_SHEET);
        lines.addAll(ExcelColumns.GROUP_NOTES);
        for (ImportTemplate t : templates) {
            lines.add("# Sheet " + TemplateRegistry.sheetName(t));
            lines.addAll(t.columnNotes());
        }
        return lines;
    }

    byte[] write(List<String> guide, List<Sheet> sheets) {
        // SXSSF: giữ ít dòng trong RAM khi xuất bộ lớn.
        try (var wb = new SXSSFWorkbook(100); var out = new ByteArrayOutputStream()) {
            Font bold = wb.createFont();
            bold.setBold(true);
            CellStyle head = wb.createCellStyle();
            head.setFont(bold);
            var guideSheet = wb.createSheet(GUIDE_SHEET);
            guideSheet.setColumnWidth(0, 40000);
            guideSheet.createRow(0).createCell(SheetMarker.COLUMN).setCellValue(SheetMarker.write(SheetMarker.Section.GUIDE));
            guideSheet.setColumnHidden(SheetMarker.COLUMN, true);
            for (int i = 0; i < guide.size(); i++) {
                String line = guide.get(i);
                var cell = (i == 0 ? guideSheet.getRow(0) : guideSheet.createRow(i)).createCell(0);
                cell.setCellValue(line.startsWith("# ") ? line.substring(2) : line);
                if (line.startsWith("# ")) {
                    cell.setCellStyle(head);
                }
            }
            for (Sheet s : sheets) {
                var sheet = wb.createSheet(s.name());
                var header = sheet.createRow(0);
                for (int c = 0; c < s.columns().size(); c++) {
                    var cell = header.createCell(c);
                    cell.setCellValue(s.columns().get(c));
                    cell.setCellStyle(head);
                    sheet.setColumnWidth(c, 5200);
                }
                header.createCell(SheetMarker.COLUMN).setCellValue(s.marker());
                sheet.setColumnHidden(SheetMarker.COLUMN, true);
                int r = 1;
                for (Map<String, String> data : s.rows()) {
                    var row = sheet.createRow(r);
                    for (int c = 0; c < s.columns().size(); c++) {
                        String v = data.get(s.columns().get(c));
                        if (v != null && !v.isEmpty()) {
                            if (v.length() > MAX_CELL) {
                                throw ApiException.of(HttpStatus.BAD_REQUEST, "export_cell_too_long", s.name(), r + 1, s.columns().get(c), MAX_CELL);
                            }
                            row.createCell(c).setCellValue(v);
                        }
                    }
                    r++;
                }
            }
            wb.write(out);
            wb.dispose();
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Cột của mẫu, thêm cột mà dòng có nhưng mẫu không có (vd "Lựa chọn K", "Đáp án chỗ 7") ở cuối. */
    private static List<String> withExtra(List<String> columns, List<Map<String, String>> rows) {
        var all = new LinkedHashSet<>(columns);
        rows.forEach(r -> all.addAll(r.keySet()));
        return List.copyOf(all);
    }
}
