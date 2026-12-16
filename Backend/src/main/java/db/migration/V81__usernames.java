package db.migration;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.text.Normalizer;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

/**
 * D-208: đăng nhập bằng tên đăng nhập, email không bắt buộc. Thêm users.username (duy nhất) và deleted_username, bỏ NOT NULL
 * của email (ràng buộc duy nhất giữ nguyên, nhiều NULL không trùng nhau).
 * Tài khoản có sẵn lấy tên từ phần trước '@' của email (bỏ dấu, ký tự lạ), trùng thì nối 2, 3...; tài khoản đã xóa lấy tên giữ chỗ
 * "deleted-{id}". Logic sinh tên chép cứng ở đây (không gọi code ứng dụng) để migration không đổi theo code sau này.
 * Cột username để NULL được ở mức DB: bản chạy cũ (rollback) chưa biết cột này vẫn tạo được tài khoản; ứng dụng mới luôn ghi.
 */
public class V81__usernames extends BaseJavaMigration {

    private static final int MAX = 30;

    @Override
    public void migrate(Context context) throws Exception {
        Connection conn = context.getConnection();
        try (Statement st = conn.createStatement()) {
            st.execute("ALTER TABLE users ADD COLUMN username varchar(30)");
            st.execute("ALTER TABLE users ADD COLUMN deleted_username varchar(30)");
            st.execute("ALTER TABLE users ALTER COLUMN email DROP NOT NULL");
        }
        Set<String> used = new HashSet<>();
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT id, email, status FROM users ORDER BY id");
             PreparedStatement up = conn.prepareStatement("UPDATE users SET username = ? WHERE id = ?")) {
            while (rs.next()) {
                long id = rs.getLong(1);
                String name = "DELETED".equals(rs.getString(3)) ? "deleted-" + id : unique(base(rs.getString(2)), used);
                used.add(name);
                up.setString(1, name);
                up.setLong(2, id);
                up.addBatch();
            }
            up.executeBatch();
        }
        try (Statement st = conn.createStatement()) {
            st.execute("ALTER TABLE users ADD CONSTRAINT uq_users_username UNIQUE (username)");
        }
    }

    static String base(String email) {
        String local = email == null ? "" : email.contains("@") ? email.substring(0, email.indexOf('@')) : email;
        String b = Normalizer.normalize(local.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replace('đ', 'd').replaceAll("[^a-z0-9._]", "").replaceAll("^[._]+", "");
        if (b.length() < 3) {
            b = "user" + b;
        }
        return b.substring(0, Math.min(b.length(), MAX - 6));
    }

    static String unique(String base, Set<String> used) {
        if (!used.contains(base)) {
            return base;
        }
        for (int i = 2; ; i++) {
            if (!used.contains(base + i)) {
                return base + i;
            }
        }
    }
}
