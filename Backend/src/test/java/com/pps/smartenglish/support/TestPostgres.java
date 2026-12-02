package com.pps.smartenglish.support;

import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Một container PostgreSQL 17 cho mỗi JVM test (Ryuk dọn khi JVM thoát). Đăng ký trong META-INF/spring.factories
 * nên mọi context Spring của test tự trỏ vào đây; test không dùng Spring gọi {@link #freshDatabase()}.
 */
public class TestPostgres implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    private static final PostgreSQLContainer<?> DB = new PostgreSQLContainer<>("postgres:17-alpine")
            .withCommand("postgres", "-c", "max_connections=500"); // nhiều context Spring được cache, mỗi context một pool

    static {
        DB.start();
    }

    @Override
    public void initialize(ConfigurableApplicationContext ctx) {
        TestPropertyValues.of("spring.datasource.url=" + DB.getJdbcUrl(), "spring.datasource.username=" + DB.getUsername(),
                "spring.datasource.password=" + DB.getPassword()).applyTo(ctx);
    }

    /** Database trống riêng trong cùng container, cho test migration chạy từng bước. */
    public static DataSource freshDatabase() {
        String name = "t_" + UUID.randomUUID().toString().replace("-", "");
        new org.springframework.jdbc.core.JdbcTemplate(new DriverManagerDataSource(DB.getJdbcUrl(), DB.getUsername(), DB.getPassword()))
                .execute("create database " + name);
        return new DriverManagerDataSource(DB.getJdbcUrl().replaceFirst("/[^/?]+(\\?|$)", "/" + name + "$1"), DB.getUsername(), DB.getPassword());
    }
}
