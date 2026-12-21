package db.migration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pps.smartenglish.lessoncontent.phones.CmuDict;
import com.pps.smartenglish.lessoncontent.phones.Pronunciation;
import com.pps.smartenglish.lessoncontent.phones.StressedPhones;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.LinkedHashMap;
import java.util.Map;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

/**
 * D-241: điền chuỗi âm có dấu nhấn cho mục glossary và câu Đọc to từ có sẵn, theo đúng luật của CMS: chỉ lấy bản CMUdict khi bỏ
 * dấu nhấn ra đúng phones đang lưu (chuỗi Biên tập viên đã sửa tay thì không biết dấu nhấn, giữ NULL / không thêm khóa). Đi theo lô
 * id tăng dần như V85, mỗi lô đọc từ điển một lượt; không đụng phones nên điểm chấm không đổi.
 */
public class V88__stressed_phones_backfill extends BaseJavaMigration {

    private static final int BATCH = 2000;
    private static final ObjectMapper JSON = new ObjectMapper();

    @Override
    public void migrate(Context context) throws Exception {
        Connection conn = context.getConnection();
        CmuDict dict = CmuDict.classpath();
        glossary(conn, dict);
        questions(conn, dict);
    }

    private static void glossary(Connection conn, CmuDict dict) throws Exception {
        long afterId = 0;
        while (true) {
            Map<Long, String[]> rows = new LinkedHashMap<>(); // id → {phrase, phones}
            try (PreparedStatement ps = conn.prepareStatement("SELECT id, phrase, phones FROM lesson_glossary"
                    + " WHERE phones IS NOT NULL AND stressed_phones IS NULL AND id > ? ORDER BY id LIMIT " + BATCH)) {
                ps.setLong(1, afterId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        rows.put(rs.getLong(1), new String[] {rs.getString(2), rs.getString(3)});
                    }
                }
            }
            if (rows.isEmpty()) {
                return;
            }
            Map<String, Pronunciation> found = dict.pronunciationsFor(rows.values().stream().map(r -> r[0]).toList());
            try (PreparedStatement up = conn.prepareStatement("UPDATE lesson_glossary SET stressed_phones = ? WHERE id = ?")) {
                for (var row : rows.entrySet()) {
                    String stressed = StressedPhones.resolve(row.getValue()[1], found.get(row.getValue()[0]), null);
                    if (stressed != null) {
                        up.setString(1, stressed);
                        up.setLong(2, row.getKey());
                        up.addBatch();
                    }
                }
                up.executeBatch();
            }
            afterId = rows.keySet().stream().mapToLong(Long::longValue).max().orElseThrow();
        }
    }

    /** payload kiểu json: đọc, thêm khóa stressedPhones, ghi lại; không đổi answer_version vì phần chấm không đổi. */
    private static void questions(Connection conn, CmuDict dict) throws Exception {
        long afterId = 0;
        while (true) {
            Map<Long, ObjectNode> rows = new LinkedHashMap<>();
            try (PreparedStatement ps = conn.prepareStatement("SELECT id, payload::text FROM questions"
                    + " WHERE type = 'PRONOUNCE_WORD' AND payload IS NOT NULL AND id > ? ORDER BY id LIMIT " + BATCH)) {
                ps.setLong(1, afterId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        if (JSON.readTree(rs.getString(2)) instanceof ObjectNode o) {
                            rows.put(rs.getLong(1), o);
                        } else {
                            rows.put(rs.getLong(1), null);
                        }
                    }
                }
            }
            if (rows.isEmpty()) {
                return;
            }
            Map<String, Pronunciation> found = dict.pronunciationsFor(rows.values().stream()
                    .filter(o -> o != null && o.path("word").isTextual()).map(o -> o.path("word").asText()).toList());
            try (PreparedStatement up = conn.prepareStatement("UPDATE questions SET payload = ?::json WHERE id = ?")) {
                for (var row : rows.entrySet()) {
                    ObjectNode p = row.getValue();
                    if (p == null || p.has("stressedPhones") || !p.path("word").isTextual() || !p.path("phones").isTextual()) {
                        continue;
                    }
                    String stressed = StressedPhones.resolve(p.path("phones").asText(), found.get(p.path("word").asText()), null);
                    if (stressed != null) {
                        p.put("stressedPhones", stressed);
                        up.setString(1, JSON.writeValueAsString(p));
                        up.setLong(2, row.getKey());
                        up.addBatch();
                    }
                }
                up.executeBatch();
            }
            afterId = rows.keySet().stream().mapToLong(Long::longValue).max().orElseThrow();
        }
    }
}
