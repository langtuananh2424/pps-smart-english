package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.placement.domain.PlacementAttempt;
import com.pps.smartenglish.placement.domain.PlacementSession;
import java.time.Instant;

/** Chỗ duy nhất tính chặng của lượt (đặc tả 17.4): máy chủ tính từ dữ liệu, không lưu. */
public enum PlacementStage {
    AUTO, CHOOSE_SESSION, WAITING, READY, WRITING, SPEAKING, GRADING, DONE;

    public static final String CANCELLED = "CANCELLED";
    public static final String ABSENT = "ABSENT";
    public static final String DECLINED = "DECLINED";

    record At(PlacementStage stage, String sessionIssue) {}

    /**
     * Trạng thái của màn quản trị (17.5) viết bằng SQL để lọc được: a = placement_attempts, s = placement_sessions,
     * sg = dòng điểm Nói (đều LEFT JOIN); ADMIN_STATUS_PARAMS tham số đều là giờ hiện tại. Phải khớp of().
     */
    public static final String ADMIN_STATUS_SQL = "CASE WHEN a.submitted_at IS NULL THEN 'IN_PROGRESS'"
            + " WHEN a.writing_time_limit_sec IS NULL THEN 'DONE'"
            + " WHEN a.writing_submitted_at IS NULL THEN CASE WHEN a.writing_started_at IS NULL THEN 'NEED_WRITING' ELSE 'WRITING' END"
            + " WHEN a.has_speaking AND sg.band IS NULL THEN CASE WHEN a.speaking_absent_at IS NOT NULL THEN 'ABSENT'"
            + " WHEN a.speaking_invited_at IS NOT NULL OR a.speaking_requested_at IS NOT NULL THEN 'SPEAKING'"
            + " WHEN s.id IS NULL OR s.status = 'CANCELLED' THEN 'NEED_SESSION'"
            + " WHEN s.starts_at > ? THEN 'BOOKED' ELSE 'SPEAKING' END"
            + " WHEN a.overall_band IS NULL THEN 'GRADING' ELSE 'DONE' END";

    public static final int ADMIN_STATUS_PARAMS = 1;

    /** session: ca lượt đang giữ, null nếu chưa chọn; speakingGraded: đã có band Nói. */
    static At of(PlacementAttempt a, PlacementSession session, boolean speakingGraded, Instant now) {
        if (!a.submitted()) {
            return new At(AUTO, null);
        }
        if (!a.hasWriting()) {
            return new At(DONE, null);
        }
        if (a.getWritingSubmittedAt() == null) {
            return new At(a.getWritingStartedAt() == null ? READY : WRITING, null);
        }
        if (a.hasSpeaking() && !speakingGraded) {
            return speaking(a, session, now);
        }
        return new At(a.getOverallBand() == null ? GRADING : DONE, null);
    }

    /** Sau khi nộp Viết, chưa có band Nói. Chặng SPEAKING cũng là lúc giáo viên được duyệt, mời, chấm. */
    private static At speaking(PlacementAttempt a, PlacementSession session, Instant now) {
        if (a.getSpeakingAbsentAt() != null) {
            return new At(CHOOSE_SESSION, ABSENT);
        }
        // đã được mời thì sửa hay hủy ca không làm gián đoạn
        if (a.getSpeakingInvitedAt() != null || a.speakingPending()) {
            return new At(SPEAKING, null);
        }
        String declined = a.getSpeakingDeclinedAt() == null ? null : DECLINED;
        if (session == null) {
            return new At(CHOOSE_SESSION, declined);
        }
        if (session.cancelled()) {
            return new At(CHOOSE_SESSION, CANCELLED);
        }
        return now.isBefore(session.getStartsAt()) ? new At(WAITING, declined) : new At(SPEAKING, null);
    }
}
