package com.pps.smartenglish.exercise.bulk;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * app.import.*: trần tài nguyên của nhập hàng loạt (D-138: con số cấu hình được, có mặc định).
 * maxEntryBytes và minInflateRatio chặn zip bomb trong file xlsx; maxHashFill giới hạn số câu cũ tính dấu vân tay tạm mỗi lần so trùng; maxGroups giới hạn số Phần + Nhóm trong một gói.
 * maxWord*: trần số nút XML, đoạn, dòng bảng của file Word (đếm trước khi dựng tài liệu trong bộ nhớ); maxWordReads số file Word đọc cùng lúc.
 * maxMetaPartBytes: trần tổng của [Content_Types] + .rels, và tổng của styles + theme (POI dựng cả DOM); maxExcelReads số file Excel đọc cùng lúc.
 * maxConfirmBytes là trần thân yêu cầu ở bước xác nhận: rộng hơn maxFileBytes vì gói gửi lại do server dựng (có cả trường rỗng)
 * và dòng Excel đã giải nén lớn hơn file xlsx.
 */
@ConfigurationProperties(prefix = "app.import")
public record ImportProperties(
        @DefaultValue("2097152") long maxFileBytes,
        @DefaultValue("500") int maxRows,
        @DefaultValue("200000") int maxPasteChars,
        @DefaultValue("20971520") long maxEntryBytes,
        @DefaultValue("0.01") double minInflateRatio,
        @DefaultValue("2000") int maxHashFill,
        @DefaultValue("200") int maxGroups,
        @DefaultValue("4194304") long maxConfirmBytes,
        @DefaultValue("400000") int maxWordNodes,
        @DefaultValue("30000") int maxWordParagraphs,
        @DefaultValue("5000") int maxWordRows,
        @DefaultValue("2") int maxWordReads,
        @DefaultValue("1048576") long maxMetaPartBytes,
        @DefaultValue("2") int maxExcelReads) {

    @ConstructorBinding
    public ImportProperties {}

    public ImportProperties(long maxFileBytes, int maxRows, int maxPasteChars, long maxEntryBytes, double minInflateRatio,
                            int maxHashFill, int maxGroups, long maxConfirmBytes) {
        this(maxFileBytes, maxRows, maxPasteChars, maxEntryBytes, minInflateRatio, maxHashFill, maxGroups, maxConfirmBytes,
                400_000, 30_000, 5_000, 2, 1_048_576, 2);
    }
}
