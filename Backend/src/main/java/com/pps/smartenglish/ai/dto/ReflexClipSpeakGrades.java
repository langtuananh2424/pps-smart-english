package com.pps.smartenglish.ai.dto;

import java.util.List;

/**
 * Output cấu trúc của reflex-clip-speak.md (D-247, bước 3 Clip phản xạ): mỗi bản ghi một mức đúng ý, điểm GV (ngữ pháp và từ vựng) và
 * DM (mạch lạc, phát triển ý) 0..100, một câu nhận xét. Đủ mọi id.
 */
public record ReflexClipSpeakGrades(List<Item> items) {

    public record Item(long id, String level, int gv, int dm, String note) {}
}
