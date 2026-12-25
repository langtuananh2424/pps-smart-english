package com.pps.smartenglish.exercise.bulk;

import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.error.Msg;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import org.apache.poi.openxml4j.opc.ContentTypes;
import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.xwpf.usermodel.UnderlinePatterns;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFStyle;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.apache.xmlbeans.XmlObject;
import org.springframework.http.HttpStatus;
import org.springframework.web.util.HtmlUtils;

final class WordSource implements ImportSource {

    private record Heading(String name, SheetMarker.Section section, TemplateRegistry.Resolved resolved, List<String> columns) {}

    private final OPCPackage pkg;
    private final TemplateRegistry templates;
    private final ImportProperties props;

    WordSource(OPCPackage pkg, TemplateRegistry templates, ImportProperties props) {
        this.pkg = pkg;
        this.templates = templates;
        this.props = props;
    }

    @Override
    public String name() {
        return "WORD";
    }

    @Override
    public Parsed read() {
        try {
            checkXml(); // trước khi XWPF dựng cả tài liệu trong bộ nhớ
            var doc = new XWPFDocument(pkg);
            return readBody(doc, headingStyles(doc));
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw OfficeImportFile.invalid();
        }
    }

    /** Cấm DTD và giới hạn cỡ cây XML trên mọi phần: vài trăm KB nén có thể thành hàng triệu nút (hàng GB bộ nhớ). */
    private void checkXml() throws Exception {
        var factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        long nodes = 0;
        int paragraphs = 0;
        int rows = 0;
        for (var part : pkg.getParts()) {
            // core.xml không cho đọc thô; POI đã parse nó (cấm DOCTYPE) lúc mở gói.
            if (ContentTypes.CORE_PROPERTIES_PART.equals(part.getContentType())) {
                continue;
            }
            try (var in = part.getInputStream()) {
                var xml = factory.createXMLStreamReader(in);
                while (xml.hasNext()) {
                    int event = xml.next();
                    if (event == XMLStreamConstants.DTD) {
                        throw OfficeImportFile.invalid();
                    }
                    if (event == XMLStreamConstants.START_ELEMENT) {
                        nodes += 1 + xml.getAttributeCount() + xml.getNamespaceCount();
                        paragraphs += "p".equals(xml.getLocalName()) ? 1 : 0;
                        rows += "tr".equals(xml.getLocalName()) ? 1 : 0;
                    } else if (event == XMLStreamConstants.COMMENT || event == XMLStreamConstants.PROCESSING_INSTRUCTION) {
                        nodes++;
                    }
                    if (nodes > props.maxWordNodes() || paragraphs > props.maxWordParagraphs() || rows > props.maxWordRows()) {
                        throw ApiException.of(HttpStatus.BAD_REQUEST, "import_word_too_complex",
                                props.maxWordParagraphs(), props.maxWordRows());
                    }
                }
            } catch (XMLStreamException e) {
                // Đếm cả phần khai không phải XML: XWPF nạp theo quan hệ, không theo loại đã khai. Ảnh thật thì hỏng ngay byte đầu.
                if (part.getContentType().endsWith("xml")) {
                    throw OfficeImportFile.invalid();
                }
            }
        }
    }

    /** Mã kiểu mang tên tiêu đề. Dựng một lần: XWPFStyles.getStyle dò cả danh sách, gọi cho từng đoạn thì thành bậc hai. */
    private static Set<String> headingStyles(XWPFDocument doc) {
        Set<String> seen = new HashSet<>();
        Set<String> headings = new HashSet<>();
        var styles = doc.getStyles();
        for (var style : styles == null ? List.<XWPFStyle>of() : styles.getStyles()) {
            String id = style.getStyleId();
            // trùng mã thì kiểu đứng đầu thắng, như getStyle
            if (id != null && seen.add(id) && style.getName() != null && style.getName().matches("(?i)heading [1-9]")) {
                headings.add(id);
            }
        }
        return headings;
    }

    private Parsed readBody(XWPFDocument doc, Set<String> headingStyles) {
        List<SourceRow> rows = new ArrayList<>();
        List<Msg> warnings = new ArrayList<>();
        Heading pending = null;
        boolean guide = false;
        int table = 0;
        int paragraph = 0;
        int outside = 0;
        for (var block : doc.getBodyElements()) {
            if (block instanceof XWPFParagraph p) {
                paragraph++;
                String text = p.getText().strip();
                if (isHeading(p, headingStyles) && !text.isEmpty()) {
                    if (pending != null) {
                        warnings.add(Msg.of("import_word_missing_table", pending.name()));
                    }
                    guide = TemplateWorkbook.GUIDE_SHEET.equals(text);
                    pending = heading(text);
                    if (!guide && pending == null) {
                        warnings.add(Msg.of("import_word_heading_skipped", paragraph));
                    }
                } else if (!guide && (!text.isBlank() || hasPicture(p.getCTP()))) {
                    outside++;
                }
            } else if (block instanceof XWPFTable t) {
                table++;
                if (pending == null) {
                    warnings.add(Msg.of("import_word_table_skipped", table));
                } else {
                    readTable(t, pending, table, rows);
                    pending = null;
                }
            } else {
                outside++;
            }
        }
        if (pending != null) {
            warnings.add(Msg.of("import_word_missing_table", pending.name()));
        }
        if (outside > 0) {
            warnings.add(Msg.of("import_word_outside_table", outside));
        }
        return new Parsed(rows, warnings);
    }

    private static boolean isHeading(XWPFParagraph p, Set<String> headingStyles) {
        String id = p.getStyle();
        var properties = p.getCTP().getPPr();
        return (id != null && id.matches("(?i)heading[1-9]"))
                || headingStyles.contains(id)
                || (properties != null && properties.isSetOutlineLvl() && properties.getOutlineLvl().getVal().intValue() < 9);
    }

    private Heading heading(String title) {
        if (TemplateWorkbook.PARTS_SHEET.equals(title)) {
            return new Heading(title, SheetMarker.Section.PARTS, null, ExcelColumns.groupColumns(true));
        }
        if (TemplateWorkbook.GROUPS_SHEET.equals(title)) {
            return new Heading(title, SheetMarker.Section.GROUPS, null, ExcelColumns.groupColumns(false));
        }
        return templates.resolve(title).filter(t -> TemplateRegistry.sheetName(t.template()).equals(title))
                .map(t -> new Heading(title, SheetMarker.Section.QUESTION, t, t.template().columns())).orElse(null);
    }

    private void readTable(XWPFTable table, Heading heading, int number, List<SourceRow> out) {
        String location = heading.name() + " #" + number;
        var rows = table.getRows();
        if (rows.isEmpty()) {
            add(out, SourceRow.bad(location, 1, heading.section(), Msg.of("import_word_columns")));
            return;
        }
        var header = rows.getFirst();
        Msg error = structureError(header, heading.columns().size());
        if (error != null) {
            add(out, SourceRow.bad(location, 1, heading.section(), error));
            return;
        }
        var columns = header.getTableCells().stream().map(c -> plainText(c).strip()).toList();
        if (!new HashSet<>(columns).equals(new HashSet<>(heading.columns()))) {
            add(out, SourceRow.bad(location, 1, heading.section(), Msg.of("import_word_columns")));
            return;
        }
        for (int i = 1; i < rows.size(); i++) {
            var row = rows.get(i);
            error = structureError(row, columns.size());
            if (error != null) {
                add(out, SourceRow.bad(location, i + 1, heading.section(), error));
                continue;
            }
            Map<String, String> cells = new LinkedHashMap<>();
            for (int c = 0; c < columns.size(); c++) {
                String column = columns.get(c);
                var cell = row.getCell(c);
                String value = cellText(cell, column).strip();
                if (!value.isBlank()) {
                    cells.put(column, value);
                }
            }
            if (!cells.isEmpty()) {
                add(out, heading.resolved() == null ? SourceRow.group(location, i + 1, heading.section(), cells)
                        : SourceRow.parsed(location, i + 1, heading.resolved(), cells));
            }
        }
    }

    private void add(List<SourceRow> rows, SourceRow row) {
        if (rows.size() >= (long) props.maxRows() + props.maxGroups()) {
            throw ApiException.of(HttpStatus.BAD_REQUEST, "import_too_many_rows", props.maxRows());
        }
        rows.add(row);
    }

    private static Msg structureError(XWPFTableRow row, int width) {
        if (hasPicture(row.getCtRow())) {
            return Msg.of("import_word_embedded_picture");
        }
        for (var cell : row.getTableCells()) {
            var properties = cell.getCTTc().getTcPr();
            if (properties != null && (properties.isSetHMerge() || properties.isSetVMerge()
                    || (properties.isSetGridSpan() && !java.math.BigInteger.ONE.equals(properties.getGridSpan().getVal())))) {
                return Msg.of("import_word_merged_cells");
            }
            if (!cell.getTables().isEmpty()) {
                return Msg.of("import_word_columns");
            }
        }
        return row.getTableCells().size() == width ? null : Msg.of("import_word_columns");
    }

    private static boolean hasPicture(XmlObject fragment) {
        try (var cursor = fragment.newCursor(); var end = fragment.newCursor()) {
            end.toEndToken();
            while (cursor.toNextToken() != org.apache.xmlbeans.XmlCursor.TokenType.NONE && cursor.isLeftOf(end)) {
                if (cursor.isStart()) {
                    String name = cursor.getName().getLocalPart();
                    if ("drawing".equals(name) || "pict".equals(name)) {
                        return true;
                    }
                }
            }
            return false;
        }
    }

    private static String plainText(XWPFTableCell cell) {
        return String.join("\n", cell.getParagraphs().stream().map(XWPFParagraph::getText).toList());
    }

    private static String cellText(XWPFTableCell cell, String column) {
        String text = plainText(cell);
        // getRuns bỏ qua content control: khi đó giữ chữ thuần để không mất nội dung.
        if (!ExcelColumns.supportsRichText(column) || BaseTemplate.HTML_TAG.matcher(text).find()
                || cell.getParagraphs().stream().anyMatch(p -> p.getIRuns().size() != p.getRuns().size())
                || cell.getParagraphs().stream().flatMap(p -> p.getRuns().stream()).noneMatch(r -> !formatTags(r).isEmpty())) {
            return text;
        }
        return String.join("<br>", cell.getParagraphs().stream().map(p -> {
            var html = new StringBuilder();
            for (var run : p.getRuns()) {
                String value = HtmlUtils.htmlEscape(run.text(), "UTF-8").replace("\n", "<br>");
                if (!value.isEmpty()) {
                    for (String tag : formatTags(run)) {
                        value = "<" + tag + ">" + value + "</" + tag + ">";
                    }
                    html.append(value);
                }
            }
            return html.toString();
        }).toList());
    }

    private static List<String> formatTags(XWPFRun run) {
        List<String> tags = new ArrayList<>();
        if (run.isBold()) tags.add("strong");
        if (run.isItalic()) tags.add("em");
        if (run.getUnderline() != UnderlinePatterns.NONE) tags.add("u");
        if (run.isStrikeThrough() || run.isDoubleStrikeThrough()) tags.add("s");
        var alignment = run.getVerticalAlignment();
        if (alignment != null) {
            switch (alignment.toString()) {
                case "subscript" -> tags.add("sub");
                case "superscript" -> tags.add("sup");
            }
        }
        return tags;
    }
}
