package com.pps.smartenglish.catalog.dto;

import com.pps.smartenglish.catalog.domain.PracticeSkill;
import java.util.List;

/** FR-LMS-06: phần học linh hoạt của topic. Dùng chung cho cây CMS, lộ trình học viên và danh mục công khai. */
public final class SectionDtos {

    public static final String LESSON = "LESSON";
    public static final String BANK = "BANK";
    public static final String FLASHCARD = "FLASHCARD";

    private SectionDtos() {}

    /** kind: LESSON (bài giảng), BANK (bộ bài tập) hoặc FLASHCARD (bộ thẻ từ). */
    public record ItemRef(String kind, Long id) {}

    /** id, title, skill null ở nhóm cuối của học viên: các mục chưa xếp phần. */
    public record SectionNode(Long id, String title, PracticeSkill skill, List<ItemRef> items) {}

    public record TopicLayout(int version, List<SectionNode> sections, List<ItemRef> unsectioned) {}

    /** Thay cả bố cục: id phần null = tạo mới; phần cũ vắng mặt = xóa. */
    public record SaveLayout(Integer version, List<SectionInput> sections, List<ItemRef> unsectioned) {}

    public record SectionInput(Long id, String title, PracticeSkill skill, List<ItemRef> items) {}

    /** D-232: nhân bản một phần; version là bố cục client đang xem. */
    public record DuplicateSection(Integer version) {}
}
