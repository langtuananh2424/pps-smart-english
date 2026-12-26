package com.pps.smartenglish.exercise.bulk;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.util.List;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFStyle;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTStyle;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STPageOrientation;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STStyleType;
import org.springframework.stereotype.Component;

@Component
public class TemplateWord {

    private static final String HEADING = "Heading1";

    public byte[] build(List<ImportTemplate> templates) {
        try (var doc = new XWPFDocument(); var out = new ByteArrayOutputStream()) {
            // Khổ ngang để giữ đủ cột cho các dạng có nhiều lựa chọn.
            var page = doc.getDocument().getBody().addNewSectPr().addNewPgSz();
            page.setOrient(STPageOrientation.LANDSCAPE);
            page.setW(BigInteger.valueOf(23811));
            page.setH(BigInteger.valueOf(16838));
            var style = CTStyle.Factory.newInstance();
            style.setStyleId(HEADING);
            style.setType(STStyleType.PARAGRAPH);
            style.addNewName().setVal("heading 1");
            var properties = style.addNewPPr();
            properties.addNewOutlineLvl().setVal(BigInteger.ZERO);
            properties.addNewKeepNext();
            doc.createStyles().addStyle(new XWPFStyle(style));

            heading(doc, TemplateWorkbook.GUIDE_SHEET);
            for (String line : List.of(
                    "Mỗi tiêu đề đi cùng một bảng. Giữ đủ cột và đúng tên cột, tránh gộp ô.",
                    "Xóa hoặc sửa các dòng ví dụ trước khi nhập. Dùng khóa để liên kết câu, Nhóm và Phần.",
                    "Tải ảnh, audio và video lên Thư viện media rồi điền mã M kèm số. Lưu file .docx.")) {
                doc.createParagraph().createRun().setText(line);
            }
            for (var sheet : TemplateWorkbook.sampleSheets(templates)) {
                heading(doc, sheet.name());
                var table = doc.createTable(sheet.rows().size() + 1, sheet.columns().size());
                table.setWidth("100%");
                table.getRow(0).setRepeatHeader(true);
                for (int c = 0; c < sheet.columns().size(); c++) {
                    String column = sheet.columns().get(c);
                    writeCell(table.getRow(0).getCell(c), column, true);
                    for (int r = 0; r < sheet.rows().size(); r++) {
                        writeCell(table.getRow(r + 1).getCell(c), sheet.rows().get(r).getOrDefault(column, ""), false);
                    }
                }
            }
            doc.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void heading(XWPFDocument doc, String text) {
        var p = doc.createParagraph();
        p.setStyle(HEADING);
        var run = p.createRun();
        run.setBold(true);
        run.setFontSize(14);
        run.setText(text);
    }

    private static void writeCell(XWPFTableCell cell, String text, boolean header) {
        var paragraph = cell.getParagraphs().getFirst();
        paragraph.setSpacingAfter(0);
        var run = paragraph.createRun();
        run.setFontSize(9);
        run.setBold(header);
        boolean first = true;
        for (String line : text.split("\\R", -1)) {
            if (!first) {
                run.addBreak();
            }
            run.setText(line);
            first = false;
        }
    }
}
