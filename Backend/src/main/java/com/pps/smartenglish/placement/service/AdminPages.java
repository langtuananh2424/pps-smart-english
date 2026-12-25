package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.shared.web.ListPage;

/** Danh sách của nhân viên đầu vào luôn theo số trang; thiếu page là trang 1. */
final class AdminPages {

    private static final int DEFAULT_LIMIT = 20;
    private static final int MAX_LIMIT = 100;

    private AdminPages() {}

    static ListPage of(String page, String limit) {
        return ListPage.of(page == null || page.isBlank() ? "1" : page, limit, null, DEFAULT_LIMIT, MAX_LIMIT);
    }
}
