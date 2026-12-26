package com.pps.smartenglish.provision.excel;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.pps.smartenglish.exercise.bulk.ImportProperties;
import com.pps.smartenglish.exercise.bulk.OfficeReadLimit;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.error.ErrorMessages;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** File Excel nhỏ nhưng phần styles/manifest phình phải bị chặn trước khi POI dựng DOM; quá số file đọc cùng lúc trả 429. */
class StudentSheetReaderGuardTest {

    private static final ImportProperties PROPS = new ImportProperties(2_097_152, 500, 200_000, 20_971_520, 0.01, 2_000, 200, 4_194_304);

    private static StudentSheetReader reader(ImportProperties props) {
        return new StudentSheetReader(props, Mockito.mock(ErrorMessages.class), new OfficeReadLimit(props));
    }

    @Test
    void readsAnOrdinaryWorkbook() throws Exception {
        assertDoesNotThrow(() -> reader(PROPS).read(workbook(null, null)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"xl/styles.xml", "[Content_Types].xml", "_rels/.rels"})
    void rejectsAnOversizedMetadataPart(String part) throws Exception {
        byte[] file = workbook(part, padding(1_200_000));
        var error = assertThrows(ApiException.class, () -> reader(PROPS).read(file));
        assertEquals("import_file_invalid", error.getCode());
    }

    @Test
    void rejectsWith429WhenAllReadSlotsAreBusy() throws Exception {
        var limit = new OfficeReadLimit(PROPS);
        var reader = new StudentSheetReader(PROPS, Mockito.mock(ErrorMessages.class), limit);
        byte[] file = workbook(null, null);
        // mặc định 2 chỗ: chiếm hết rồi đọc thêm
        var error = assertThrows(ApiException.class, () -> limit.excel(() -> limit.excel(() -> reader.read(file))));
        assertEquals("rate_limited", error.getCode());
        assertDoesNotThrow(() -> reader.read(file), "chỗ được trả lại sau lỗi");
    }

    /** Chú thích XML ngẫu nhiên: phình nhưng không bị luật tỷ lệ nén của POI bắt. */
    private static String padding(int size) {
        var text = new StringBuilder("<!--");
        while (text.length() < size) {
            text.append(UUID.randomUUID().toString().replace("-", ""));
        }
        return text.append("-->").toString();
    }

    private static byte[] workbook(String part, String padding) throws Exception {
        var source = new ByteArrayOutputStream();
        try (var book = new XSSFWorkbook()) {
            var sheet = book.createSheet("a");
            var header = sheet.createRow(0);
            header.createCell(0).setCellValue("Tên đăng nhập");
            header.createCell(1).setCellValue("Họ và tên");
            var row = sheet.createRow(1);
            row.createCell(0).setCellValue("hv1");
            row.createCell(1).setCellValue("A");
            book.write(source);
        }
        var out = new ByteArrayOutputStream();
        try (var in = new ZipInputStream(new ByteArrayInputStream(source.toByteArray())); var zip = new ZipOutputStream(out)) {
            for (var e = in.getNextEntry(); e != null; e = in.getNextEntry()) {
                String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                if (e.getName().equals(part)) {
                    int end = text.lastIndexOf("</");
                    text = text.substring(0, end) + padding + text.substring(end);
                }
                zip.putNextEntry(new ZipEntry(e.getName()));
                zip.write(text.getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }
}
