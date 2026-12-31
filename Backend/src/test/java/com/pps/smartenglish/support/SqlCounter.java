package com.pps.smartenglish.support;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.datasource.DelegatingDataSource;

/**
 * Đếm câu SQL ở mức JDBC trên luồng hiện tại: gồm cả Hibernate lẫn JdbcTemplate (ThreadSqlCounter chỉ thấy Hibernate).
 * Dùng bằng {@code @Import(SqlCounter.class)}.
 */
@TestConfiguration(proxyBeanMethods = false)
public class SqlCounter {

    private static final ThreadLocal<long[]> COUNT = ThreadLocal.withInitial(() -> new long[1]);

    public static void reset() {
        COUNT.get()[0] = 0;
    }

    public static long count() {
        long n = COUNT.get()[0];
        if (n == 0) {
            throw new AssertionError("Không đếm được câu SQL nào trên luồng này");
        }
        return n;
    }

    @Bean
    static BeanPostProcessor countingDataSource() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String name) {
                return bean instanceof DataSource ds && name.equals("dataSource") ? new Counting(ds) : bean;
            }
        };
    }

    private static final class Counting extends DelegatingDataSource {

        Counting(DataSource target) {
            super(target);
        }

        @Override
        public Connection getConnection() throws SQLException {
            Connection c = super.getConnection();
            return (Connection) Proxy.newProxyInstance(SqlCounter.class.getClassLoader(), new Class<?>[] {Connection.class}, (p, m, args) -> {
                if (m.getName().startsWith("prepare") || m.getName().equals("createStatement")) {
                    COUNT.get()[0]++;
                }
                try {
                    return m.invoke(c, args);
                } catch (InvocationTargetException e) {
                    throw e.getTargetException();
                }
            });
        }
    }
}
