package com.pps.smartenglish.support;

import org.hibernate.resource.jdbc.spi.StatementInspector;

/**
 * Đếm câu SQL Hibernate chuẩn bị trên luồng hiện tại (MockMvc chạy request ngay trên luồng test). Không dùng thống kê Hibernate:
 * số đó toàn cục, nên job @Scheduled (OrderExpiryJob mỗi phút...) chen vào lúc đo làm số đếm nhảy.
 * Bật bằng {@code @TestPropertySource(properties = ThreadSqlCounter.PROPERTY)}.
 */
public class ThreadSqlCounter implements StatementInspector {

    public static final String PROPERTY =
            "spring.jpa.properties.hibernate.session_factory.statement_inspector=com.pps.smartenglish.support.ThreadSqlCounter";

    private static final ThreadLocal<long[]> COUNT = ThreadLocal.withInitial(() -> new long[1]);

    @Override
    public String inspect(String sql) {
        COUNT.get()[0]++;
        return sql;
    }

    public static void reset() {
        COUNT.get()[0] = 0;
    }

    /** Số câu từ lần reset() gần nhất. Bằng 0 nghĩa là quên bật bộ đếm: báo lỗi để phép so 0 == 0 không lọt. */
    public static long count() {
        long n = COUNT.get()[0];
        if (n == 0) {
            throw new AssertionError("Không đếm được câu SQL nào trên luồng này: test đã khai ThreadSqlCounter.PROPERTY chưa?");
        }
        return n;
    }
}
