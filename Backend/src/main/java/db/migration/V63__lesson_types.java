package db.migration;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

/**
 * D-185: tách Bài giảng (Lesson) khỏi hai dạng bài tập Video phản xạ & Video từ kết nối.
 * Đổi lessons.type sang 5 phân loại theo mục đích bài giảng (THEORY, VOCABULARY, GRAMMAR, SKILLS, REVIEW).
 */
public class V63__lesson_types extends BaseJavaMigration {

    @Override
    public void migrate(Context context) throws Exception {
        Connection conn = context.getConnection();
        List<String> old = typeChecks(conn);
        try (Statement st = conn.createStatement()) {
            for (String name : old) {
                st.execute("ALTER TABLE lessons DROP CONSTRAINT \"" + name + "\"");
            }
            st.execute("UPDATE lessons SET type = 'VOCABULARY' WHERE type = 'CONNECTIVE_VIDEO'");
            st.execute("UPDATE lessons SET type = 'SKILLS' WHERE type = 'REFLEX_VIDEO'");
            st.execute("ALTER TABLE lessons ADD CONSTRAINT ck_lessons_type_v2 CHECK (type IN ("
                    + "'THEORY', 'VOCABULARY', 'GRAMMAR', 'SKILLS', 'REVIEW'))");
        }
    }

    private static List<String> typeChecks(Connection conn) throws Exception {
        List<String> names = new ArrayList<>();
        String sql = "SELECT tc.constraint_name FROM information_schema.table_constraints tc "
                + "JOIN information_schema.check_constraints cc ON cc.constraint_name = tc.constraint_name "
                + "AND cc.constraint_schema = tc.constraint_schema "
                + "WHERE LOWER(tc.table_name) = 'lessons' AND LOWER(tc.table_schema) = LOWER(?) "
                + "AND tc.constraint_type = 'CHECK' AND LOWER(cc.check_clause) LIKE '%connective_video%'";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, conn.getSchema());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    names.add(rs.getString(1));
                }
            }
        }
        return names;
    }
}
