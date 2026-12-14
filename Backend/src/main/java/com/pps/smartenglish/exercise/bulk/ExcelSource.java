package com.pps.smartenglish.exercise.bulk;

import com.pps.smartenglish.exercise.bulk.ImportSource.SourceRow;
import com.pps.smartenglish.shared.error.ApiException;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.util.XMLHelper;
import org.apache.poi.xssf.eventusermodel.ReadOnlySharedStringsTable;
import org.apache.poi.xssf.eventusermodel.XSSFReader;
import org.apache.poi.xssf.eventusermodel.XSSFSheetXMLHandler;
import org.apache.poi.xssf.eventusermodel.XSSFSheetXMLHandler.SheetContentsHandler;
import org.apache.poi.xssf.usermodel.XSSFComment;
import org.springframework.http.HttpStatus;
import org.xml.sax.InputSource;

/**
 * Đọc xlsx theo luồng SAX (không dựng cả workbook vào RAM) và dừng ngay khi vượt số dòng. Chặn file độc bằng
 * ZipSecureFile (tỉ lệ nén, cỡ mục giải nén) và parser XML của POI (XMLHelper) đã tắt DOCTYPE/thực thể ngoài (XXE).
 * Mỗi sheet ứng với một dạng câu hỏi, hoặc Phần/Nhóm, theo dấu trong ô ẩn (SheetMarker); dòng đầu là tiêu đề cột.
 */
final class ExcelSource implements ImportSource {

    /** Số cột tối đa đọc mỗi dòng: vượt là file bất thường, bỏ phần thừa. */
    private static final int MAX_COLUMNS = 80;

    private final byte[] data;
    private final TemplateRegistry templates;
    private final ImportProperties props;

    ExcelSource(byte[] data, TemplateRegistry templates, ImportProperties props) {
        this.data = data;
        this.templates = templates;
        this.props = props;
    }

    @Override
    public String name() {
        return "EXCEL";
    }

    @Override
    public Parsed read() {
        if (data.length > props.maxFileBytes()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "import_file_too_large", "File quá lớn (tối đa " + props.maxFileBytes() / 1024 + " KB)");
        }
        // Cấu hình tĩnh của POI; đặt lại mỗi lần để không phụ thuộc thứ tự khởi động.
        ZipSecureFile.setMinInflateRatio(props.minInflateRatio());
        ZipSecureFile.setMaxEntrySize(props.maxEntryBytes());
        List<SourceRow> rows = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        try (OPCPackage pkg = OPCPackage.open(new ByteArrayInputStream(data))) {
            XSSFReader reader = new XSSFReader(pkg);
            var strings = new ReadOnlySharedStringsTable(pkg);
            var styles = reader.getStylesTable();
            var sheets = (XSSFReader.SheetIterator) reader.getSheetsData();
            while (sheets.hasNext()) {
                try (InputStream in = sheets.next()) {
                    readSheet(sheets.getSheetName(), in, strings, styles, rows, warnings);
                }
            }
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw invalid(e);
        }
        return new Parsed(rows, warnings);
    }

    private void readSheet(String sheetName, InputStream in, ReadOnlySharedStringsTable strings,
                           org.apache.poi.xssf.model.StylesTable styles, List<SourceRow> out, List<String> warnings) throws Exception {
        // Chỉ đọc dòng tiêu đề để tìm ô mã; sheet không có ô mã (Ghi chú...) thì phần còn lại không đọc và không tính trần.
        // Trần chung cho câu + Phần/Nhóm (+1: dòng tiêu đề); trần riêng từng loại do bộ kiểm gói báo.
        var collector = new Collector(props.maxRows() + props.maxGroups() + 1 - out.size());
        var xml = XMLHelper.newXMLReader();
        xml.setContentHandler(new XSSFSheetXMLHandler(styles, strings, collector, new DataFormatter(Locale.ROOT), false));
        try {
            xml.parse(new InputSource(in));
        } catch (Exception e) {
            if (!causedBy(e, HeaderRead.class)) {
                throw e;
            }
        }
        // Loại sheet và dạng câu chỉ nhận qua dấu trong ô ẩn (D-193), không dựa vào tên sheet.
        var marker = collector.marker == null ? Optional.<SheetMarker.Marker>empty() : SheetMarker.read(collector.marker);
        if (marker.isPresent() && marker.get().section() == SheetMarker.Section.GUIDE) {
            return;
        }
        var resolved = marker.filter(m -> m.section() == SheetMarker.Section.QUESTION).flatMap(m -> templates.resolveCode(m.code()));
        boolean groupSheet = marker.isPresent() && marker.get().section() != SheetMarker.Section.QUESTION;
        if (resolved.isEmpty() && !groupSheet) {
            if (collector.marker == null) {
                warnings.add("Bỏ qua sheet \"" + sheetName + "\": thiếu mã dạng câu hỏi trong mẫu");
            } else {
                for (var raw : collector.rows.stream().skip(1).toList()) {
                    out.add(SourceRow.bad(sheetName, raw.rowNum + 1, "Mã dạng hoặc phiên bản trong mẫu không hợp lệ, hãy tải file mẫu mới"));
                }
            }
            return;
        }
        if (collector.rows.isEmpty()) {
            return;
        }
        Map<Integer, String> header = collector.rows.get(0).cells;
        for (var raw : collector.rows.subList(1, collector.rows.size())) {
            Map<String, String> cells = new LinkedHashMap<>();
            raw.cells.forEach((col, value) -> {
                String h = header.get(col);
                if (h != null && !h.isBlank()) {
                    cells.put(h, value);
                }
            });
            out.add(groupSheet ? SourceRow.group(sheetName, raw.rowNum + 1, marker.get().section(), cells)
                    : SourceRow.parsed(sheetName, raw.rowNum + 1, resolved.get(), cells));
        }
    }

    private ApiException invalid(Exception e) {
        if (causedBy(e, TooManyRows.class)) {
            return new ApiException(HttpStatus.BAD_REQUEST, "import_too_many_rows", "Tối đa " + props.maxRows() + " câu mỗi lần nhập");
        }
        // Không đưa thông điệp của thư viện ra ngoài: có thể lộ chi tiết nội bộ.
        return new ApiException(HttpStatus.BAD_REQUEST, "import_file_invalid",
                "Không đọc được file: cần file Excel .xlsx đúng định dạng và không bị hỏng");
    }

    private static boolean causedBy(Throwable e, Class<? extends Throwable> type) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (type.isInstance(t)) {
                return true;
            }
        }
        return false;
    }

    private static final class TooManyRows extends RuntimeException {
        TooManyRows() {
            super(null, null, false, false);
        }
    }

    /** Đã có dòng tiêu đề của sheet chỉ cần đọc tiêu đề: dừng parser. */
    private static final class HeaderRead extends RuntimeException {
        HeaderRead() {
            super(null, null, false, false);
        }
    }

    private record RawRow(int rowNum, TreeMap<Integer, String> cells) {}

    /** Gom các dòng không rỗng của một sheet; vượt limit thì ném TooManyRows để dừng parser giữa chừng. */
    private static final class Collector implements SheetContentsHandler {

        final List<RawRow> rows = new ArrayList<>();
        private final int limit;
        private boolean headerOnly = true; // chỉ đọc tiếp nếu dòng tiêu đề có ô mã
        private RawRow current;
        String marker; // nội dung ô mã dạng (SheetMarker) ở dòng tiêu đề, null nếu sheet không có

        Collector(int limit) {
            this.limit = limit;
        }

        @Override
        public void startRow(int rowNum) {
            current = new RawRow(rowNum, new TreeMap<>());
        }

        @Override
        public void endRow(int rowNum) {
            if (!current.cells.isEmpty()) {
                rows.add(current);
                if (rows.size() > limit) {
                    throw new TooManyRows();
                }
            }
            if (headerOnly && (!rows.isEmpty() || marker != null)) {
                if (marker == null || marker.contains("sheet=GUIDE")) { // sheet Hướng dẫn: không đọc tiếp
                    throw new HeaderRead();
                }
                headerOnly = false;
            }
        }

        @Override
        public void cell(String cellReference, String formattedValue, XSSFComment comment) {
            if (cellReference == null || formattedValue == null || formattedValue.isBlank()) {
                return;
            }
            int col = new CellReference(cellReference).getCol();
            if (col == SheetMarker.COLUMN) {
                if (rows.isEmpty()) { // chỉ ô ở dòng tiêu đề; ô cùng cột ở dòng dữ liệu không đổi dạng cả sheet
                    marker = formattedValue;
                }
            } else if (col < MAX_COLUMNS) {
                current.cells.put(col, formattedValue.strip());
            }
        }
    }
}
