package db.migration;

import com.pps.smartenglish.lessoncontent.phones.CmuDict;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.LinkedHashMap;
import java.util.Map;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

/**
 * FR-AI-05 (D-237): điền lesson_glossary.phones cho các mục có sẵn từ CMUdict. Đi theo lô id tăng dần, mỗi lô đọc từ điển
 * một lượt theo luồng và chỉ giữ các từ của lô, nên bộ nhớ không phình theo số mục hay cỡ từ điển. Mục có từ không tra được
 * giữ NULL (web ẩn micro, Biên tập viên tự nhập). Dùng chung CmuDict (lớp thuần, không Spring) với CMS để hai nơi tách từ như nhau.
 */
public class V85__glossary_phones_backfill extends BaseJavaMigration {

    private static final int BATCH = 2000;

    @Override
    public void migrate(Context context) throws Exception {
        Connection conn = context.getConnection();
        CmuDict dict = CmuDict.classpath();
        long afterId = 0;
        while (true) {
            Map<Long, String> rows = nextBatch(conn, afterId);
            if (rows.isEmpty()) {
                return;
            }
            Map<String, String> phones = dict.phonesFor(rows.values());
            try (PreparedStatement up = conn.prepareStatement("UPDATE lesson_glossary SET phones = ? WHERE id = ? AND phones IS NULL")) {
                for (var row : rows.entrySet()) {
                    String p = phones.get(row.getValue());
                    if (p != null) {
                        up.setString(1, p);
                        up.setLong(2, row.getKey());
                        up.addBatch();
                    }
                }
                up.executeBatch();
            }
            afterId = rows.keySet().stream().mapToLong(Long::longValue).max().orElseThrow();
        }
    }

    private static Map<Long, String> nextBatch(Connection conn, long afterId) throws Exception {
        Map<Long, String> rows = new LinkedHashMap<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id, phrase FROM lesson_glossary WHERE phones IS NULL AND id > ? ORDER BY id LIMIT " + BATCH)) {
            ps.setLong(1, afterId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.put(rs.getLong(1), rs.getString(2));
                }
            }
        }
        return rows;
    }
}
