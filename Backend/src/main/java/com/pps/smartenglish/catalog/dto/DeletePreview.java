package com.pps.smartenglish.catalog.dto;

import java.util.List;

/** Xem trước xóa cả nhánh (FR-ADM-01/02): số mục sẽ bị xóa và lý do chặn (rỗng = xóa được). */
public record DeletePreview(Counts counts, List<String> blockers) {

    /** Số mục theo loại, gồm cả mục gốc. */
    public record Counts(long levels, long topics, long lessons, long banks, long questions, long flashcardSets) {
    }
}
