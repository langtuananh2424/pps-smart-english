package com.pps.smartenglish.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.pps.smartenglish.support.TestPostgres;
import java.util.List;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/** D-231 (V96): tách quyền cms.manage mà không ai mất hay thêm quyền ngoài ý muốn. */
class V96CmsPermissionsMigrationTest {

    private final DataSource ds = TestPostgres.freshDatabase();
    private final JdbcTemplate jdbc = new JdbcTemplate(ds);

    private void migrate(String target) {
        Flyway.configure().dataSource(ds).locations("classpath:db/migration", "classpath:db/migration-pg").target(target).load().migrate();
    }

    private long id(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    private List<String> cmsOfRole(String role) {
        return jdbc.queryForList("""
                select p.code from roles r join role_permissions rp on rp.role_id = r.id join permissions p on p.id = rp.permission_id
                where r.code = ? and p.module = 'cms' order by p.code
                """, String.class, role);
    }

    @Test
    void copiesRolesAndOverridesThenGrantsAuthoringToTeachers() {
        migrate("94");
        long custom = id("insert into roles (code, name) values ('CUSTOM_CMS', 'Custom') returning id");
        jdbc.update("insert into role_permissions (role_id, permission_id) select ?, id from permissions where code = 'cms.content'", custom);
        long granted = id("insert into users (email) values ('v96-grant@example.com') returning id");
        long revoked = id("insert into users (email) values ('v96-revoke@example.com') returning id");
        jdbc.update("""
                insert into user_permission_overrides (user_id, permission_id, effect, expires_at)
                select ?, id, 'GRANT', timestamptz '2030-01-01 00:00:00Z' from permissions where code = 'cms.content'
                """, granted);
        jdbc.update("""
                insert into user_permission_overrides (user_id, permission_id, effect)
                select ?, id, 'REVOKE' from permissions where code = 'cms.content'
                """, revoked);

        migrate("96");

        var both = List.of("cms.content", "cms.manage");
        for (String role : List.of("CUSTOM_CMS", "EDITOR", "ADMIN")) {
            assertEquals(both, cmsOfRole(role), role);
        }
        for (String role : List.of("TEACHER", "TRAINING_MANAGER")) {
            assertEquals(List.of("cms.content"), cmsOfRole(role), role);
        }
        assertEquals(List.of(), cmsOfRole("ASSISTANT"));
        for (long user : List.of(granted, revoked)) {
            assertEquals(1, id("""
                    select count(distinct (o.effect, o.expires_at)) from user_permission_overrides o where o.user_id = ?
                    """, user));
            assertEquals(2, id("select count(*) from user_permission_overrides where user_id = ?", user));
        }
    }
}
