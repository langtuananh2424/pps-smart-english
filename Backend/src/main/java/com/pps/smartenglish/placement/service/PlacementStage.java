package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.placement.domain.PlacementStep;
import java.util.List;
import java.util.Set;

/** Chỗ duy nhất tính chặng của lượt làm theo từng phần (đặc tả 17.5): tính từ các phần, không lưu. */
public enum PlacementStage {
    READY, RUNNING, SPEAKING, GRADING, DONE;

    /**
     * Trạng thái của màn quản trị viết bằng SQL để lọc được, a = placement_attempts. READY, RUNNING, SPEAKING là
     * IN_PROGRESS; phải khớp of().
     */
    public static final String ADMIN_STATUS_SQL = "CASE WHEN a.submitted_at IS NULL THEN 'IN_PROGRESS'"
            + " WHEN a.stepped AND EXISTS (SELECT 1 FROM placement_steps m WHERE m.attempt_id = a.id"
            + " AND m.skill IN ('WRITING', 'SPEAKING') AND NOT EXISTS (SELECT 1 FROM placement_manual_grades g"
            + " WHERE g.attempt_id = m.attempt_id AND g.skill = m.skill AND g.graded_at IS NOT NULL)) THEN 'GRADING' ELSE 'DONE' END";

    /** Phần đang tới lượt: phần chưa xong đầu tiên; steps đã xếp theo position. */
    static PlacementStep current(List<PlacementStep> steps) {
        return steps.stream().filter(s -> !s.finished()).findFirst().orElse(null);
    }

    /** graded: kỹ năng chấm tay đã có điểm. */
    static PlacementStage of(List<PlacementStep> steps, Set<String> graded) {
        var current = current(steps);
        if (current == null) {
            return steps.stream().anyMatch(s -> PlacementParts.manual(s.getSkill()) && !graded.contains(s.getSkill()))
                    ? GRADING : DONE;
        }
        if (PlacementParts.SPEAKING.equals(current.getSkill())) {
            return SPEAKING;
        }
        return current.getStartedAt() == null ? READY : RUNNING;
    }
}
