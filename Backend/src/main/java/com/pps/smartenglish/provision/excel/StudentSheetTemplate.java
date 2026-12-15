package com.pps.smartenglish.provision.excel;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

/**
 * File mẫu nhập học viên (D-206): sheet "Học viên" chỉ có dòng tiêu đề, ví dụ nằm ở sheet "Hướng dẫn" để không ai lỡ tạo
 * tài khoản cho tên đăng nhập ví dụ. Cột để kiểu chữ để Excel không tự đổi ngày sinh theo định dạng của máy.
 */
@Component
public class StudentSheetTemplate {

    static final String DATA_SHEET = "Học viên";
    static final String GUIDE_SHEET = "Hướng dẫn";

    private static final List<String> GUIDE = List.of(
            "Điền mỗi học viên một dòng ở sheet \"Học viên\", giữ nguyên dòng tiêu đề.",
            "Tên đăng nhập: bắt buộc, không trùng nhau trong file. 3–30 ký tự: chữ không dấu, số, dấu chấm hoặc gạch dưới, bắt đầu bằng chữ hoặc số.",
            "Học viên đã có tài khoản: ghi đúng tên đăng nhập của tài khoản đó để cấp thêm khóa hoặc xếp lớp.",
            "Email: không bắt buộc. Có email thì gửi được lời mời qua email; không có thì chọn cấp mật khẩu tạm.",
            "Họ và tên: bắt buộc với học viên chưa có tài khoản, tối đa 100 ký tự.",
            "Ngày sinh: không bắt buộc, dạng dd/mm/yyyy, ví dụ 05/09/2012. Học viên sửa lại được khi thiết lập tài khoản.",
            "Tối đa 500 học viên và 2 MB mỗi file.",
            "Học viên dưới 18 tuổi cần phụ huynh đồng ý điều khoản ở lần đăng nhập đầu tiên.",
            "Ví dụ: an.nguyen | an.nguyen@truong.edu.vn | Nguyễn Văn An | 05/09/2012");

    public byte[] build() {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle text = wb.createCellStyle();
            text.setDataFormat(wb.createDataFormat().getFormat("@"));
            CellStyle bold = wb.createCellStyle();
            Font font = wb.createFont();
            font.setBold(true);
            bold.setFont(font);
            bold.setDataFormat(text.getDataFormat());

            Sheet data = wb.createSheet(DATA_SHEET);
            Row header = data.createRow(0);
            List<String> cols = List.of(StudentSheetReader.USERNAME, StudentSheetReader.EMAIL, StudentSheetReader.NAME,
                    StudentSheetReader.DOB);
            for (int c = 0; c < cols.size(); c++) {
                header.createCell(c).setCellValue(cols.get(c));
                header.getCell(c).setCellStyle(bold);
                data.setDefaultColumnStyle(c, text);
            }
            data.setColumnWidth(0, 24 * 256);
            data.setColumnWidth(1, 36 * 256);
            data.setColumnWidth(2, 30 * 256);
            data.setColumnWidth(3, 14 * 256);
            data.createFreezePane(0, 1);

            Sheet guide = wb.createSheet(GUIDE_SHEET);
            guide.setColumnWidth(0, 110 * 256);
            for (int i = 0; i < GUIDE.size(); i++) {
                guide.createRow(i).createCell(0).setCellValue(GUIDE.get(i));
            }
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
