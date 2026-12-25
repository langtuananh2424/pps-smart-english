package com.pps.smartenglish.exercise.bulk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.shared.error.ApiException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.apache.poi.poifs.filesystem.POIFSFileSystem;
import org.apache.poi.util.Units;
import org.apache.poi.xwpf.usermodel.Document;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class WordSourceTest {

    private static final ImportProperties PROPS = properties(2_097_152, 20_971_520, 0.01);
    private final TemplateRegistry templates = new TemplateRegistry(List.of());

    @Test
    void generatedTemplatesBuildTheSamePackageForEveryType() {
        var registry = new TemplateRegistry(List.of(new ChoiceTemplates.Mcq(), new NewTypeTemplates.Multi(),
                new NewTypeTemplates.TrueFalse(), new NewTypeTemplates.GapFill(), new NewTypeTemplates.Match(),
                new ChoiceTemplates.Order(), new LanguageTemplates.PickInText(), new LanguageTemplates.FixError(),
                new LanguageTemplates.Rewrite(), new LanguageTemplates.Writing(), new LanguageTemplates.Speaking(),
                new LanguageTemplates.PronounceWord()));
        var word = OfficeImportFile.read(new TemplateWord().build(registry.all()), PROPS,
                (pkg, docx) -> new WordSource(pkg, registry, PROPS).read());
        var excel = OfficeImportFile.read(new TemplateWorkbook().build(registry.all()), PROPS,
                (pkg, docx) -> new ExcelSource(pkg, registry, PROPS).read());
        assertTrue(word.warnings().isEmpty(), word.warnings()::toString);
        var pack = ExcelRows.build(word.rows());
        assertEquals(registry.all().size(), pack.questions().stream().map(q -> q.type()).distinct().count());
        assertTrue(pack.questions().stream().allMatch(q -> q.origin().error() == null));
        assertTrue(pack.parts().stream().allMatch(g -> g.origin().error() == null));
        assertTrue(pack.groups().stream().allMatch(g -> g.origin().error() == null));
        var json = new ObjectMapper();
        assertEquals(json.valueToTree(ExcelRows.build(excel.rows())), json.valueToTree(pack));
    }

    @Test
    void preservesParagraphsAndSupportedRichTextAndWarnsAboutContentOutsideTable() throws Exception {
        byte[] data = word(doc -> {
            doc.createParagraph().createRun().setText("Ghi chú bên ngoài");
            var row = partTable(doc).getRow(1);
            row.getCell(0).setText("P1");
            var cell = row.getCell(ExcelColumns.groupColumns(true).indexOf(ExcelColumns.PASSAGE));
            cell.getParagraphs().getFirst().createRun().setText("One < two");
            cell.addParagraph().createRun().setText("Next line");
            var transcript = row.getCell(ExcelColumns.groupColumns(true).indexOf(ExcelColumns.TRANSCRIPT));
            var run = transcript.getParagraphs().getFirst().createRun();
            run.setBold(true);
            run.setText("A & é ở");
            transcript.addParagraph().createRun().setText("Next line");
        });
        var parsed = read(data, PROPS);
        assertEquals(List.of("import_word_outside_table"), parsed.warnings().stream().map(w -> w.code()).toList());
        var part = ExcelRows.build(parsed.rows()).parts().getFirst();
        assertEquals("One < two\nNext line", part.passageHtml());
        assertEquals("<strong>A &amp; é ở</strong><br>Next line", part.transcriptHtml());
    }

    @Test
    void reportsMissingAndMisspelledColumnsOnTheHeaderOfEachTable() throws Exception {
        byte[] data = word(doc -> {
            partTable(doc).getRow(0).removeCell(0);
            var header = partTable(doc).getRow(0);
            header.getCell(0).getParagraphs().getFirst().getRuns().getFirst().setText("Sai tên", 0);
        });
        var rows = read(data, PROPS).rows();
        assertEquals(2, rows.size());
        assertEquals("Phần #1", rows.get(0).sheet());
        assertEquals("Phần #2", rows.get(1).sheet());
        for (var row : rows) {
            assertEquals(1, row.line());
            assertEquals("import_word_columns", row.error().code());
        }
        assertEquals("import_word_columns", ExcelRows.build(rows).parts().getFirst().origin().error().code());
    }

    @Test
    void reportsMergedCellsAndPastedPictureAtTheirOwnRows() throws Exception {
        byte[] data = word(doc -> {
            var table = partTable(doc);
            table.getRow(1).getCell(0).getCTTc().addNewTcPr().addNewGridSpan().setVal(BigInteger.TWO);
            var run = table.createRow().getCell(0).getParagraphs().getFirst().createRun();
            byte[] pixel = Base64.getDecoder().decode(
                    "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aX1cAAAAASUVORK5CYII=");
            try {
                run.addPicture(new ByteArrayInputStream(pixel), Document.PICTURE_TYPE_PNG, "pixel.png", Units.toEMU(1), Units.toEMU(1));
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        var rows = read(data, PROPS).rows();
        assertEquals(List.of(2, 3), rows.stream().map(ImportSource.SourceRow::line).toList());
        assertEquals(List.of("import_word_merged_cells", "import_word_embedded_picture"), rows.stream().map(r -> r.error().code()).toList());
    }

    @Test
    void rejectsLimitsAndUnsupportedFilesAndLeavesAnEmptyDocumentWithoutRows() throws Exception {
        byte[] data = word(doc -> partTable(doc).getRow(1).getCell(0).setText("P1"));
        assertBad("import_file_too_large", data, properties(data.length - 1, 20_971_520, 0.01));
        assertBad("import_file_invalid", data, properties(2_097_152, 256, 0.01));
        byte[] repetitive = word(doc -> doc.createParagraph().createRun().setText("z".repeat(110_000)));
        assertTrue(repetitive.length < PROPS.maxFileBytes());
        assertBad("import_file_invalid", repetitive, PROPS);
        assertBad("import_file_invalid", ole2("WordDocument"), PROPS);
        assertBad("import_file_invalid", ole2("EncryptedPackage"), PROPS);
        assertBad("import_file_invalid", new byte[0], PROPS);
        assertBad("import_file_invalid", "not a Word file".getBytes(StandardCharsets.UTF_8), PROPS);
        assertTrue(read(word(doc -> {}), PROPS).rows().isEmpty());
    }

    @Test
    void refusesDoctypeInDocumentXml() throws Exception {
        var output = new ByteArrayOutputStream();
        try (var in = new ZipInputStream(new ByteArrayInputStream(word(doc -> {})));
             var zip = new ZipOutputStream(output)) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                byte[] data = in.readAllBytes();
                zip.putNextEntry(new ZipEntry(e.getName()));
                if ("word/document.xml".equals(e.getName())) {
                    String xml = new String(data, StandardCharsets.UTF_8);
                    int offset = xml.indexOf("?>") + 2;
                    xml = xml.substring(0, offset) + "<!DOCTYPE w:document>" + xml.substring(offset);
                    data = xml.getBytes(StandardCharsets.UTF_8);
                }
                zip.write(data);
                zip.closeEntry();
            }
        }
        assertBad("import_file_invalid", output.toByteArray(), PROPS);
    }

    @Test
    void acceptsATableAtTheQuestionLimitAndRejectsOneBeyondTheRowCeiling() throws Exception {
        assertEquals(500, read(word(doc -> filled(doc, 500)), PROPS).rows().size());
        assertBad("import_word_too_complex", word(doc -> filled(doc, 5_001)), PROPS);
    }

    @Test
    void countsXmlPartsDeclaredAsAnotherType() throws Exception {
        var output = new ByteArrayOutputStream();
        try (var in = new ZipInputStream(new ByteArrayInputStream(word(doc -> doc.createStyles())));
                var zip = new ZipOutputStream(output)) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                if ("[Content_Types].xml".equals(e.getName())) {
                    String styles = "application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml";
                    assertTrue(text.contains(styles));
                    text = text.replace(styles, "image/png");
                } else if ("word/styles.xml".equals(e.getName())) {
                    var random = new java.util.Random(1);
                    var many = new StringBuilder("<x>");
                    for (int i = 0; i < 400_001; i++) {
                        many.append("<a").append(random.nextInt(1_000)).append("/>");
                    }
                    text = many.append("</x>").toString();
                }
                zip.putNextEntry(new ZipEntry(e.getName()));
                zip.write(text.getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        assertBad("import_word_too_complex", output.toByteArray(), PROPS);
    }

    private static void filled(XWPFDocument doc, int rows) {
        var table = partTable(doc);
        for (int i = 1; i <= rows; i++) {
            var row = i < table.getNumberOfRows() ? table.getRow(i) : table.createRow();
            row.getTableCells().forEach(c -> c.setText(java.util.UUID.randomUUID().toString())); // ngẫu nhiên để không vướng chặn zip bomb
        }
    }

    private void assertBad(String code, byte[] data, ImportProperties props) {
        var error = assertThrows(ApiException.class, () -> read(data, props));
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        assertEquals(code, error.getCode());
    }

    private ImportSource.Parsed read(byte[] data, ImportProperties props) {
        return OfficeImportFile.read(data, props, (pkg, word) -> {
            assertTrue(word);
            return new WordSource(pkg, templates, props).read();
        });
    }

    private static ImportProperties properties(long size, long entrySize, double ratio) {
        return new ImportProperties(size, 500, 200_000, entrySize, ratio, 2_000, 200, 4_194_304);
    }

    private static byte[] word(Consumer<XWPFDocument> content) throws Exception {
        try (var doc = new XWPFDocument(); var out = new ByteArrayOutputStream()) {
            content.accept(doc);
            doc.write(out);
            return out.toByteArray();
        }
    }

    private static XWPFTable partTable(XWPFDocument doc) {
        var heading = doc.createParagraph();
        heading.setStyle("Heading1");
        heading.createRun().setText("Phần");
        var columns = ExcelColumns.groupColumns(true);
        var table = doc.createTable(2, columns.size());
        for (int c = 0; c < columns.size(); c++) {
            table.getRow(0).getCell(c).setText(columns.get(c));
        }
        return table;
    }

    private static byte[] ole2(String entry) throws Exception {
        try (var fs = new POIFSFileSystem(); var out = new ByteArrayOutputStream()) {
            fs.getRoot().createDocument(entry, new ByteArrayInputStream(new byte[]{0}));
            fs.writeFilesystem(out);
            return out.toByteArray();
        }
    }
}
