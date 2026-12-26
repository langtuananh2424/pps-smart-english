package com.pps.smartenglish.catalog.port;

import java.util.Collection;
import java.util.List;

/** Phạm vi bộ câu hỏi người đang đăng nhập được soạn; exercise cài đặt để catalog không phụ thuộc ngược. */
public interface BankAccess {

    /** content: chủ đề, bài giảng, bài luyện tập; manage: khóa, cấp độ, đề thi. */
    record Scope(boolean content, boolean manage) {}

    Scope scope();

    /** Bỏ các bộ ngoài phạm vi. */
    List<Long> visibleIds(Collection<Long> bankIds);

    /** 404 bank_not_found nếu bộ không tồn tại hoặc ngoài phạm vi. */
    void requireVisible(long bankId);
}
