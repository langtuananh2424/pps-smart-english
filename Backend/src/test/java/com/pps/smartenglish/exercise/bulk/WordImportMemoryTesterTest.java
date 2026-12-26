package com.pps.smartenglish.exercise.bulk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pps.smartenglish.shared.error.ApiException;
import com.sun.management.ThreadMXBean;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.UnaryOperator;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Checklist P0: file .docx dưới 1 MB, lọt mọi giới hạn cấu hình, không được ngốn hàng GB bộ nhớ của máy chủ. */
class WordImportMemoryTesterTest {

    private static final ImportProperties PROPS = new ImportProperties(2_097_152, 500, 200_000, 20_971_520, 0.01, 2_000, 200, 4_194_304);

    @Test
    void smallFileWithManyParagraphsDoesNotExhaustMemory() throws Exception {
        assertBounded(manyParagraphs());
    }

    /** POI dựng DOM cho các phần này ngay lúc mở gói, trước khi đếm nút và ngoài số chỗ đọc cùng lúc. */
    @ParameterizedTest
    @ValueSource(strings = {"docProps/core.xml", "_rels/.rels", "word/_rels/document.xml.rels", "[Content_Types].xml"})
    void partsParsedWhileOpeningThePackageAreBoundedToo(String part) throws Exception {
        byte[] file = rewrite(Map.of(part, xml -> {
            int at = xml.lastIndexOf("</");
            return xml.substring(0, at) + tinyNodes(19_000_000) + xml.substring(at);
        }));
        assertBounded(file);
    }

    /** Dưới mọi trần số nút, nhưng mỗi đoạn dò lại toàn bộ danh sách kiểu: số đoạn nhân số kiểu. */
    @Test
    void manyParagraphsAndManyStylesDoNotHoldTheReader() throws Exception {
        var styles = new StringBuilder("<w:styles xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">");
        for (int i = 0; i < 120_000; i++) {
            styles.append("<w:style w:styleId=\"a").append(i).append("\"/>");
        }
        styles.append("</w:styles>");
        String paragraphs = "<w:p><w:pPr><w:pStyle w:val=\"zz\"/></w:pPr></w:p>".repeat(29_000);
        byte[] file = rewrite(Map.of("word/styles.xml", xml -> styles.toString(), "word/document.xml", xml -> {
            int at = xml.indexOf("<w:p");
            return xml.substring(0, at) + "<!--" + noise(200_000) + "-->" + paragraphs + xml.substring(at); // giữ tỷ lệ nén trên ngưỡng zip bomb
        }));
        assertTrue(file.length < PROPS.maxFileBytes());
        // nới trần styles để vẫn kiểm được đường đọc nhiều kiểu (mặc định 1 MB đã chặn file này)
        var wideStyles = new ImportProperties(2_097_152, 500, 200_000, 20_971_520, 0.01, 2_000, 200, 4_194_304,
                400_000, 30_000, 5_000, 2, 8_388_608, 2);
        assertTimeoutPreemptively(Duration.ofSeconds(20), () -> {
            read(file, wideStyles);
        });
    }

    private static String tinyNodes(int size) {
        var random = new Random(1);
        var out = new StringBuilder(size + 100);
        while (out.length() < size) {
            out.append("<a/>".repeat(12)).append('<').append((char) ('a' + random.nextInt(26))).append("/>");
        }
        return out.toString();
    }

    private static String noise(int size) {
        var random = new Random(1);
        var out = new StringBuilder(size);
        for (int i = 0; i < size; i++) {
            out.append((char) ('a' + random.nextInt(26)));
        }
        return out.toString();
    }

    private static void read(byte[] file) {
        read(file, PROPS);
    }

    private static void read(byte[] file, ImportProperties props) {
        OfficeImportFile.read(file, props, (pkg, word) -> new WordSource(pkg, new TemplateRegistry(List.of()), props).read());
    }

    private static void assertBounded(byte[] file) {
        assertTrue(file.length < PROPS.maxFileBytes());
        var threads = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        long before = threads.getCurrentThreadAllocatedBytes();
        try {
            read(file);
        } catch (ApiException e) {
            // bị từ chối cũng đạt, miễn là từ chối trước khi dựng cả tài liệu
        }
        long mb = (threads.getCurrentThreadAllocatedBytes() - before) / 1_048_576;
        assertTrue(mb < 500, "file " + file.length / 1024 + " KB làm máy chủ cấp phát " + mb + " MB");
    }

    private static byte[] manyParagraphs() throws Exception {
        return rewrite(Map.of("word/document.xml", xml -> {
            var random = new Random(1); // nội dung đổi nhẹ để tỷ lệ nén còn trên ngưỡng zip bomb
            var many = new StringBuilder(20_000_100);
            while (many.length() < 20_000_000) {
                many.append("<w:p><w:r><w:t>").append((char) ('a' + random.nextInt(26))).append("</w:t></w:r></w:p>");
            }
            int at = xml.indexOf("<w:p");
            return xml.substring(0, at) + many + xml.substring(at);
        }));
    }

    private static byte[] rewrite(Map<String, UnaryOperator<String>> parts) throws Exception {
        var source = new ByteArrayOutputStream();
        try (var doc = new XWPFDocument()) {
            doc.createParagraph();
            doc.createStyles();
            doc.write(source);
        }
        var out = new ByteArrayOutputStream();
        int changed = 0;
        try (var in = new ZipInputStream(new ByteArrayInputStream(source.toByteArray())); var zip = new ZipOutputStream(out)) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                byte[] data = in.readAllBytes();
                var change = parts.get(e.getName());
                if (change != null) {
                    changed++;
                    data = change.apply(new String(data, StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8);
                }
                zip.putNextEntry(new ZipEntry(e.getName()));
                zip.write(data);
                zip.closeEntry();
            }
        }
        assertEquals(parts.size(), changed);
        return out.toByteArray();
    }
}
