package db.migration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pps.smartenglish.lessoncontent.phones.ArpabetPhones;
import com.pps.smartenglish.lessoncontent.phones.CmuDict;
import com.pps.smartenglish.lessoncontent.phones.EspeakLexicon;
import com.pps.smartenglish.lessoncontent.phones.IpaPhones;
import com.pps.smartenglish.lessoncontent.phones.Pronunciation;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

/**
 * D-242: đổi chuỗi âm chấm điểm đã lưu từ ARPAbet (mô hình Charsiu, D-236) sang token IPA espeak (mô hình lv-60). Chuỗi bằng đúng bản
 * CMUdict (chưa ai sửa tay) thì lấy bản espeak của cụm từ; chuỗi Phòng Đào tạo đã sửa tay, hoặc cụm không có trong từ điển espeak,
 * thì đổi từng âm theo bảng gần đúng để giữ ý người sửa. Chuỗi không phải ARPAbet (đã đổi rồi) thì bỏ qua, nên chạy lại vô hại.
 * Câu Đọc to từ đổi payload nên tăng answer_version; không đụng stressed_phones (hiển thị vẫn theo CMUdict, D-241).
 */
public class V89__espeak_phones extends BaseJavaMigration {

    private static final int BATCH = 2000;
    private static final ObjectMapper JSON = new ObjectMapper();

    /** ARPAbet → token espeak gần nhất. AH, ER tùy dấu nhấn: nhấn thì ʌ, ɜː; không nhấn hoặc không biết thì ə, ɚ. */
    private static final Map<String, String> MAP = Map.ofEntries(
            Map.entry("AA", "ɑː"), Map.entry("AE", "æ"), Map.entry("AO", "ɔː"), Map.entry("AW", "aʊ"), Map.entry("AY", "aɪ"),
            Map.entry("B", "b"), Map.entry("CH", "tʃ"), Map.entry("D", "d"), Map.entry("DH", "ð"), Map.entry("EH", "ɛ"),
            Map.entry("EY", "eɪ"), Map.entry("F", "f"), Map.entry("G", "ɡ"), Map.entry("HH", "h"), Map.entry("IH", "ɪ"),
            Map.entry("IY", "iː"), Map.entry("JH", "dʒ"), Map.entry("K", "k"), Map.entry("L", "l"), Map.entry("M", "m"),
            Map.entry("N", "n"), Map.entry("NG", "ŋ"), Map.entry("OW", "oʊ"), Map.entry("OY", "ɔɪ"), Map.entry("P", "p"),
            Map.entry("R", "ɹ"), Map.entry("S", "s"), Map.entry("SH", "ʃ"), Map.entry("T", "t"), Map.entry("TH", "θ"),
            Map.entry("UH", "ʊ"), Map.entry("UW", "uː"), Map.entry("V", "v"), Map.entry("W", "w"), Map.entry("Y", "j"),
            Map.entry("Z", "z"), Map.entry("ZH", "ʒ"));

    @Override
    public void migrate(Context context) throws Exception {
        Connection conn = context.getConnection();
        CmuDict cmu = CmuDict.classpath();
        EspeakLexicon espeak = EspeakLexicon.classpath();
        glossary(conn, cmu, espeak);
        questions(conn, cmu, espeak);
    }

    /** Chuỗi IPA mới cho một chuỗi ARPAbet đã lưu; empty nếu chuỗi đã lưu không phải ARPAbet (giữ nguyên). */
    static Optional<String> convert(String phrase, String phones, String stressed, Map<String, Pronunciation> cmu, Map<String, String> espeak) {
        if (phones == null || !ArpabetPhones.normalise(phones).map(phones::equals).orElse(false)) {
            return Optional.empty();
        }
        Pronunciation dict = cmu.get(phrase);
        String fromEspeak = espeak.get(phrase);
        if (fromEspeak != null && dict != null && phones.equals(dict.phones())) {
            return Optional.of(fromEspeak);
        }
        return map(phones, stressed);
    }

    /** Đổi từng âm; có chuỗi dấu nhấn cùng số âm thì dùng nó để chọn ʌ/ə, ɜː/ɚ. */
    static Optional<String> map(String phones, String stressed) {
        String[] plain = phones.split(" ");
        String[] marks = stressed == null ? new String[0] : stressed.replace("|", " ").trim().split("\\s+");
        boolean aligned = marks.length == plain.length;
        List<String> out = new ArrayList<>();
        for (int i = 0; i < plain.length; i++) {
            String p = plain[i];
            boolean stressedVowel = aligned && (marks[i].endsWith("1") || marks[i].endsWith("2"));
            out.add(switch (p) {
                case "AH" -> stressedVowel ? "ʌ" : "ə";
                case "ER" -> stressedVowel ? "ɜː" : "ɚ";
                default -> MAP.get(p);
            });
        }
        return IpaPhones.normalise(String.join(" ", out));
    }

    private static void glossary(Connection conn, CmuDict cmu, EspeakLexicon espeak) throws Exception {
        long afterId = 0;
        while (true) {
            Map<Long, String[]> rows = new LinkedHashMap<>(); // id → {phrase, phones, stressed}
            try (PreparedStatement ps = conn.prepareStatement("SELECT id, phrase, phones, stressed_phones FROM lesson_glossary"
                    + " WHERE phones IS NOT NULL AND id > ? ORDER BY id LIMIT " + BATCH)) {
                ps.setLong(1, afterId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        rows.put(rs.getLong(1), new String[] {rs.getString(2), rs.getString(3), rs.getString(4)});
                    }
                }
            }
            if (rows.isEmpty()) {
                return;
            }
            List<String> phrases = rows.values().stream().map(r -> r[0]).toList();
            Map<String, Pronunciation> fromCmu = cmu.pronunciationsFor(phrases);
            Map<String, String> fromEspeak = espeak.phonesFor(phrases);
            try (PreparedStatement up = conn.prepareStatement("UPDATE lesson_glossary SET phones = ? WHERE id = ?")) {
                for (var row : rows.entrySet()) {
                    String[] r = row.getValue();
                    var next = convert(r[0], r[1], r[2], fromCmu, fromEspeak);
                    if (next.isPresent()) {
                        up.setString(1, next.get());
                        up.setLong(2, row.getKey());
                        up.addBatch();
                    }
                }
                up.executeBatch();
            }
            afterId = rows.keySet().stream().mapToLong(Long::longValue).max().orElseThrow();
        }
    }

    private static void questions(Connection conn, CmuDict cmu, EspeakLexicon espeak) throws Exception {
        long afterId = 0;
        while (true) {
            Map<Long, ObjectNode> rows = new LinkedHashMap<>();
            try (PreparedStatement ps = conn.prepareStatement("SELECT id, payload::text FROM questions"
                    + " WHERE type = 'PRONOUNCE_WORD' AND payload IS NOT NULL AND id > ? ORDER BY id LIMIT " + BATCH)) {
                ps.setLong(1, afterId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        rows.put(rs.getLong(1), JSON.readTree(rs.getString(2)) instanceof ObjectNode o ? o : null);
                    }
                }
            }
            if (rows.isEmpty()) {
                return;
            }
            List<String> words = rows.values().stream()
                    .filter(o -> o != null && o.path("word").isTextual()).map(o -> o.path("word").asText()).toList();
            Map<String, Pronunciation> fromCmu = cmu.pronunciationsFor(words);
            Map<String, String> fromEspeak = espeak.phonesFor(words);
            try (PreparedStatement up = conn.prepareStatement(
                    "UPDATE questions SET payload = ?::json, answer_version = answer_version + 1 WHERE id = ?")) {
                for (var row : rows.entrySet()) {
                    ObjectNode p = row.getValue();
                    if (p == null || !p.path("word").isTextual() || !p.path("phones").isTextual()) {
                        continue;
                    }
                    String stressed = p.path("stressedPhones").isTextual() ? p.path("stressedPhones").asText() : null;
                    var next = convert(p.path("word").asText(), p.path("phones").asText(), stressed, fromCmu, fromEspeak);
                    if (next.isPresent()) {
                        p.put("phones", next.get());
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
