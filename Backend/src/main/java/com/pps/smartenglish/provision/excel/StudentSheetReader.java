package com.pps.smartenglish.provision.excel;

import com.pps.smartenglish.exercise.bulk.ImportProperties;
import com.pps.smartenglish.exercise.bulk.OfficeReadLimit;
import com.pps.smartenglish.exercise.bulk.OpcPrecheck;
import com.pps.smartenglish.provision.dto.ProvisionDtos.Preview;
import com.pps.smartenglish.provision.dto.ProvisionDtos.StudentRow;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.error.ErrorMessages;
import com.pps.smartenglish.shared.error.Msg;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.util.XMLHelper;
import org.apache.poi.xssf.eventusermodel.ReadOnlySharedStringsTable;
import org.apache.poi.xssf.eventusermodel.XSSFReader;
import org.apache.poi.xssf.eventusermodel.XSSFSheetXMLHandler;
import org.apache.poi.xssf.eventusermodel.XSSFSheetXMLHandler.SheetContentsHandler;
import org.apache.poi.xssf.usermodel.XSSFComment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.xml.sax.InputSource;

/**
 * Đọc danh sách học viên (D-206) theo luồng SAX như nhập câu hỏi (D-195): trần dung lượng, số dòng, chặn zip bomb và XXE.
 * Lấy sheet đầu tiên có cột Tên đăng nhập ở dòng tiêu đề (D-208); cột nhận theo tên nên đổi thứ tự cột vẫn đọc được.
 */
@Component
public class StudentSheetReader {

    static final String USERNAME = "Tên đăng nhập";
    static final String EMAIL = "Email";
    static final String NAME = "Họ và tên";
    static final String DOB = "Ngày sinh";
    private static final int MAX_COLUMNS = 20;

    private final ImportProperties props;
    private final ErrorMessages messages;

    private final OfficeReadLimit readLimit;

    StudentSheetReader(ImportProperties props, ErrorMessages messages, OfficeReadLimit readLimit) {
        this.readLimit = readLimit;
        this.props = props;
        this.messages = messages;
    }

    public long maxFileBytes() {
        return props.maxFileBytes();
    }

    public Preview read(byte[] data) {
        if (data.length > props.maxFileBytes()) {
            throw tooLarge(props.maxFileBytes());
        }
        return readLimit.excel(() -> parse(data));
    }

    private Preview parse(byte[] data) {
        // Cấu hình tĩnh của POI; đặt lại mỗi lần để không phụ thuộc thứ tự khởi động.
        ZipSecureFile.setMinInflateRatio(props.minInflateRatio());
        ZipSecureFile.setMaxEntrySize(props.maxEntryBytes());
        try (OPCPackage pkg = open(data)) {
            XSSFReader reader = new XSSFReader(pkg);
            var strings = new ReadOnlySharedStringsTable(pkg);
            var styles = reader.getStylesTable();
            var sheets = reader.getSheetsData();
            while (sheets.hasNext()) {
                try (InputStream in = sheets.next()) {
                    var collector = new Collector(props.maxRows() + 1);
                    var xml = XMLHelper.newXMLReader();
                    xml.setContentHandler(new XSSFSheetXMLHandler(styles, strings, collector, new IsoDates(), false));
                    xml.parse(new InputSource(in));
                    var preview = toRows(collector.rows);
                    if (preview != null) {
                        return preview;
                    }
                }
            }
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            if (causedBy(e, TooManyRows.class)) {
                throw ApiException.of(HttpStatus.BAD_REQUEST, "import_too_many_rows").message("students_import_too_many", props.maxRows());
            }
            // Không đưa thông điệp của thư viện ra ngoài: có thể lộ chi tiết nội bộ.
            throw ApiException.of(HttpStatus.BAD_REQUEST, "import_file_invalid").message("students_import_unreadable");
        }
        throw noUsernameColumn();
    }

    private OPCPackage open(byte[] data) throws Exception {
        OpcPrecheck.check(data, props); // trước khi mở: mở gói đã dựng DOM
        return OPCPackage.open(new ByteArrayInputStream(data));
    }

    private static ApiException noUsernameColumn() {
        return ApiException.of(HttpStatus.BAD_REQUEST, "import_no_username_column", USERNAME);
    }

    /** null nếu sheet không có cột Tên đăng nhập hay Email ở dòng đầu (sheet Hướng dẫn...). */
    private Preview toRows(List<Raw> raws) {
        if (raws.isEmpty()) {
            return null;
        }
        Map<Integer, String> header = raws.get(0).cells();
        Integer username = null, email = null, name = null, dob = null;
        for (var e : header.entrySet()) {
            String h = key(e.getValue());
            if (h.equals("ten dang nhap") || h.equals("username")) {
                username = e.getKey();
            } else if (h.equals("email")) {
                email = e.getKey();
            } else if (h.equals("ho va ten") || h.equals("ho ten")) {
                name = e.getKey();
            } else if (h.equals("ngay sinh")) {
                dob = e.getKey();
            }
        }
        if (username == null) {
            if (email != null) {
                throw noUsernameColumn(); // file theo mẫu cũ chỉ có Email
            }
            return null;
        }
        List<Msg> warnings = new ArrayList<>();
        if (name == null) {
            warnings.add(Msg.of("students_name_column_missing", NAME));
        }
        List<StudentRow> rows = new ArrayList<>();
        for (Raw r : raws.subList(1, raws.size())) {
            rows.add(new StudentRow(r.rowNum() + 1, r.cells().get(username), email == null ? null : r.cells().get(email), name == null ? null : r.cells().get(name),
                    dob == null ? null : r.cells().get(dob)));
        }
        if (rows.isEmpty()) {
            throw ApiException.of(HttpStatus.BAD_REQUEST, "import_empty").message("students_import_empty");
        }
        return new Preview(rows, warnings.stream().map(messages::text).toList(), warnings.stream().map(Msg::code).toList());
    }

    /** Bỏ dấu, chữ thường: "Họ và tên", "HO VA TEN" đều khớp. */
    static String key(String header) {
        String n = Normalizer.normalize(header.strip().toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.replace('đ', 'd').replaceAll("\\s+", " ");
    }

    static ApiException tooLarge(long max) {
        return ApiException.of(HttpStatus.BAD_REQUEST, "import_file_too_large").message("import_file_too_large_kb", max / 1024);
    }

    private static boolean causedBy(Throwable e, Class<? extends Throwable> type) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (type.isInstance(t)) {
                return true;
            }
        }
        return false;
    }

    /** Ô kiểu ngày của Excel đọc thành yyyy-MM-dd để khỏi phụ thuộc định dạng hiển thị (m/d/yy...) của máy người dùng. */
    private static final class IsoDates extends DataFormatter {

        IsoDates() {
            super(Locale.ROOT);
        }

        @Override
        public String formatRawCellContents(double value, int formatIndex, String formatString, boolean use1904Windowing) {
            if (DateUtil.isADateFormat(formatIndex, formatString) && DateUtil.isValidExcelDate(value)) {
                LocalDate d = DateUtil.getLocalDateTime(value, use1904Windowing).toLocalDate();
                return d.toString();
            }
            return super.formatRawCellContents(value, formatIndex, formatString, use1904Windowing);
        }
    }

    private record Raw(int rowNum, TreeMap<Integer, String> cells) {}

    private static final class TooManyRows extends RuntimeException {
        TooManyRows() {
            super(null, null, false, false);
        }
    }

    /** Gom các dòng không rỗng; vượt trần thì dừng parser ngay. */
    private static final class Collector implements SheetContentsHandler {

        final List<Raw> rows = new ArrayList<>();
        private final int limit;
        private Raw current;

        Collector(int limit) {
            this.limit = limit;
        }

        @Override
        public void startRow(int rowNum) {
            current = new Raw(rowNum, new TreeMap<>());
        }

        @Override
        public void endRow(int rowNum) {
            if (!current.cells().isEmpty()) {
                rows.add(current);
                if (rows.size() > limit) {
                    throw new TooManyRows();
                }
            }
        }

        @Override
        public void cell(String ref, String value, XSSFComment comment) {
            if (ref == null || value == null || value.isBlank()) {
                return;
            }
            int col = new CellReference(ref).getCol();
            if (col < MAX_COLUMNS) {
                current.cells().put(col, value.strip());
            }
        }
    }
}
