package com.pps.smartenglish.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pps.smartenglish.auth.service.Usernames;
import com.pps.smartenglish.support.TestPostgres;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/** D-208: tài khoản có sẵn nhận tên đăng nhập từ email, không trùng, tài khoản đã xóa nhận tên giữ chỗ; email bỏ NOT NULL. */
class V81UsernamesMigrationTest {

    private final DataSource dataSource = TestPostgres.freshDatabase();
    private final JdbcTemplate jdbc = new JdbcTemplate(dataSource);

    private void migrate(String target) {
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration", "classpath:db/migration-pg").target(target).load()
                .migrate();
    }

    private long user(String email, String status) {
        return jdbc.queryForObject("insert into users (email, password_hash, status) values (?, 'x', ?) returning id", Long.class,
                email, status);
    }

    private String username(long id) {
        return jdbc.queryForObject("select username from users where id = ?", String.class, id);
    }

    @Test
    void backfillsUniqueValidUsernamesFromEmail() {
        migrate("80");
        long an = user("an.nguyen@truong.edu.vn", "ACTIVE");
        long anOther = user("An.Nguyen@gmail.com", "ACTIVE");
        long accented = user("Đức-Trí+tag@example.com", "LOCKED");
        long tiny = user("a@example.com", "ACTIVE");
        long dots = user("._x@example.com", "ACTIVE");
        long longName = user("abcdefghijklmnopqrstuvwxyz0123456789@example.com", "ACTIVE");
        long deleted = user("deleted-999@deleted.invalid", "DELETED");

        migrate("81");

        assertThat(username(an)).isEqualTo("an.nguyen");
        assertThat(username(anOther)).isEqualTo("an.nguyen2");
        assertThat(username(accented)).isEqualTo("ductritag");
        assertThat(username(tiny)).isEqualTo("usera");
        assertThat(username(dots)).isEqualTo("userx");
        assertThat(username(longName)).isEqualTo("abcdefghijklmnopqrstuvwx");
        assertThat(username(deleted)).isEqualTo("deleted-" + deleted);
        for (long id : new long[] {an, anOther, accented, tiny, dots, longName}) {
            assertThat(Usernames.valid(username(id))).as(username(id)).isTrue();
        }
        assertThat(jdbc.queryForObject("select count(*) from users where username is null", Integer.class)).isZero();
    }

    @Test
    void emailBecomesOptionalAndUsernameUnique() {
        migrate("81");
        jdbc.update("insert into users (username, password_hash) values ('khong.email', 'x')");
        jdbc.update("insert into users (username, password_hash) values ('khong.email2', 'x')"); // nhiều email NULL không trùng
        assertThatThrownBy(() -> jdbc.update("insert into users (username, password_hash) values ('khong.email', 'x')"))
                .isInstanceOf(DataIntegrityViolationException.class);
        // bản chạy cũ (rollback) chưa ghi username vẫn tạo được tài khoản
        jdbc.update("insert into users (email, password_hash) values ('cu@example.com', 'x')");
    }
}
