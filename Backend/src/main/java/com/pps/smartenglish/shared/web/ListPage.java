package com.pps.smartenglish.shared.web;

import com.pps.smartenglish.shared.error.ApiException;
import java.util.List;
import java.util.function.Function;
import java.util.function.LongSupplier;

/**
 * Cách đọc một danh sách: theo số trang (có page: OFFSET và đếm tổng, cho màn tra cứu, D-223) hoặc theo con trỏ như cũ.
 */
public record ListPage(int page, int size, String cursor) {

    /** Chặn OFFSET quá sâu; danh sách dài hơn thì tìm kiếm thay vì lật trang. */
    static final int MAX_PAGE = 10_000;

    public static ListPage of(String page, String limit, String cursor, int defaultSize, int maxSize) {
        int size = Cursors.size(limit, defaultSize, maxSize);
        if (page == null || page.isBlank()) {
            return new ListPage(0, size, cursor);
        }
        int n;
        try {
            n = Integer.parseInt(page);
        } catch (NumberFormatException e) {
            throw ApiException.validation("page", "Phải là số nguyên");
        }
        if (n < 1 || n > MAX_PAGE) {
            throw ApiException.validation("page", "Phải từ 1 đến " + MAX_PAGE);
        }
        return new ListPage(n, size, null);
    }

    public boolean numbered() {
        return page > 0;
    }

    /** Số dòng cần đọc: theo con trỏ thì dư một dòng để biết còn trang sau. */
    public int fetch() {
        return numbered() ? size : size + 1;
    }

    public int offset() {
        return numbered() ? (page - 1) * size : 0;
    }

    /** Trang cho Spring Data, khớp fetch() và offset(). */
    public int index() {
        return numbered() ? page - 1 : 0;
    }

    public <R, T> CursorPage<T> result(List<R> rows, Function<R, String> cursorOf, LongSupplier total, Function<List<R>, List<T>> map) {
        if (numbered()) {
            return new CursorPage<>(map.apply(rows), null, total.getAsLong());
        }
        boolean more = rows.size() > size;
        var kept = more ? rows.subList(0, size) : rows;
        return new CursorPage<>(map.apply(kept), more ? cursorOf.apply(kept.get(size - 1)) : null);
    }
}
