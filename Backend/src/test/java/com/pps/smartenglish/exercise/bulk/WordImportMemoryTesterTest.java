package com.pps.smartenglish.exercise.bulk;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pps.smartenglish.shared.error.ApiException;
import com.sun.management.ThreadMXBean;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Random;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;

/** Checklist P0: file .docx dưới 1 MB, lọt mọi giới hạn cấu hình, không được ngốn hàng GB bộ nhớ của máy chủ. */
class WordImportMemoryTesterTest {

    private static final ImportProperties PROPS = new ImportProperties(2_097_152, 500, 200_000, 20_971_520, 0.01, 2_000, 200, 4_194_304);

    @Test
    void smallFileWithManyParagraphsDoesNotExhaustMemory() throws Exception {
        byte[] file = manyParagraphs();
        assertTrue(file.length < PROPS.maxFileBytes());
        var threads = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        long before = threads.getCurrentThreadAllocatedBytes();
        try {
            OfficeImportFile.read(file, PROPS, (pkg, word) -> new WordSource(pkg, new TemplateRegistry(List.of()), PROPS).read());
        } catch (ApiException e) {
            // bị từ chối cũng đạt, miễn là từ chối trước khi dựng cả tài liệu
        }
        long mb = (threads.getCurrentThreadAllocatedBytes() - before) / 1_048_576;
        assertTrue(mb < 500, "file " + file.length / 1024 + " KB làm máy chủ cấp phát " + mb + " MB");
    }

    private static byte[] manyParagraphs() throws Exception {
        var source = new ByteArrayOutputStream();
        try (var doc = new XWPFDocument()) {
            doc.createParagraph();
            doc.write(source);
        }
        var random = new Random(1); // nội dung đổi nhẹ để tỷ lệ nén còn trên ngưỡng zip bomb
        var out = new ByteArrayOutputStream();
        try (var in = new ZipInputStream(new ByteArrayInputStream(source.toByteArray())); var zip = new ZipOutputStream(out)) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                byte[] data = in.readAllBytes();
                if ("word/document.xml".equals(e.getName())) {
                    var many = new StringBuilder(20_000_100);
                    while (many.length() < 20_000_000) {
                        many.append("<w:p><w:r><w:t>").append((char) ('a' + random.nextInt(26))).append("</w:t></w:r></w:p>");
                    }
                    String xml = new String(data, StandardCharsets.UTF_8);
                    int at = xml.indexOf("<w:p");
                    data = (xml.substring(0, at) + many + xml.substring(at)).getBytes(StandardCharsets.UTF_8);
                }
                zip.putNextEntry(new ZipEntry(e.getName()));
                zip.write(data);
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }
}
