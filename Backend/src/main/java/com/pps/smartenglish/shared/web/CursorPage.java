package com.pps.smartenglish.shared.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/** Một trang danh sách (system-design 6.1); nextCursor null = hết dữ liệu. total chỉ có khi gọi theo số trang (D-223). */
public record CursorPage<T>(List<T> data, String nextCursor, @JsonInclude(JsonInclude.Include.NON_NULL) Long total) {

    public CursorPage(List<T> data, String nextCursor) {
        this(data, nextCursor, null);
    }
}
