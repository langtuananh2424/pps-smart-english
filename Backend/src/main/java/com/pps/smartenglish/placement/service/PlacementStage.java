package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.placement.domain.PlacementAttempt;
import com.pps.smartenglish.placement.domain.PlacementSession;
import java.time.Instant;

/** Chỗ duy nhất tính chặng của lượt (đặc tả 15.3): máy chủ tính từ dữ liệu, không lưu. */
public enum PlacementStage {
    AUTO, CHOOSE_SESSION, WAITING, READY, WRITING, SPEAKING, GRADING, DONE;

    public static final String MISSED = "MISSED";
    public static final String CANCELLED = "CANCELLED";
    public static final String ABSENT = "ABSENT";

    record At(PlacementStage stage, String sessionIssue) {}

    /**
     * Trạng thái của màn quản trị (15.4, 16.4) viết bằng SQL để lọc được: a = placement_attempts, s = placement_sessions,
     * sg = dòng điểm Nói (đều LEFT JOIN); ADMIN_STATUS_PARAMS tham số đều là giờ hiện tại. Phải khớp of().
     */
    public static final String ADMIN_STATUS_SQL = "CASE WHEN a.submitted_at IS NULL THEN 'IN_PROGRESS'"
            + " WHEN a.writing_time_limit_sec IS NULL THEN 'DONE'"
            + " WHEN a.writing_submitted_at IS NOT NULL THEN CASE WHEN a.overall_band IS NOT NULL THEN 'DONE'"
            + " WHEN NOT a.has_speaking OR sg.band IS NOT NULL THEN 'GRADING'"
            + " WHEN a.speaking_absent_at IS NOT NULL THEN 'ABSENT'"
            + " WHEN NOT a.speaking_retake OR a.speaking_invited_at IS NOT NULL THEN 'SPEAKING'"
            + " WHEN s.id IS NULL OR s.status = 'CANCELLED' THEN 'NEED_SESSION'"
            + " WHEN s.starts_at > ? THEN 'BOOKED' ELSE 'SPEAKING' END"
            + " WHEN a.writing_started_at IS NOT NULL THEN 'WRITING'"
            + " WHEN s.id IS NULL OR s.status = 'CANCELLED' OR s.entry_until < ? THEN 'NEED_SESSION' ELSE 'BOOKED' END";

    public static final int ADMIN_STATUS_PARAMS = 2;

    /** session: ca lượt đang giữ, null nếu chưa chọn; speakingGraded: đã có band Nói. */
    static At of(PlacementAttempt a, PlacementSession session, boolean speakingGraded, Instant now) {
        if (!a.submitted()) {
            return new At(AUTO, null);
        }
        if (!a.hasWriting()) {
            return new At(DONE, null);
        }
        if (a.getWritingSubmittedAt() != null) {
            if (a.hasSpeaking() && !speakingGraded) {
                return speaking(a, session, now);
            }
            return new At(a.getOverallBand() == null ? GRADING : DONE, null);
        }
        if (a.getWritingStartedAt() != null) {
            return new At(WRITING, null); // đang viết mà ca bị hủy vẫn làm hết
        }
        if (session == null) {
            return new At(CHOOSE_SESSION, null);
        }
        if (session.cancelled()) {
            return new At(CHOOSE_SESSION, CANCELLED);
        }
        if (now.isAfter(session.getEntryUntil())) {
            return new At(CHOOSE_SESSION, MISSED);
        }
        return new At(now.isBefore(session.getStartsAt()) ? WAITING : READY, null);
    }

    /** Sau khi nộp Viết, chưa có band Nói. Chặng SPEAKING cũng là lúc giáo viên được mời, chấm (16.3). */
    private static At speaking(PlacementAttempt a, PlacementSession session, Instant now) {
        if (a.getSpeakingAbsentAt() != null) {
            return new At(CHOOSE_SESSION, ABSENT);
        }
        // đã được mời thì sửa hay hủy ca không làm gián đoạn
        if (a.isSpeakingRetake() && a.getSpeakingInvitedAt() == null) {
            if (session == null) {
                return new At(CHOOSE_SESSION, null);
            }
            if (session.cancelled()) {
                return new At(CHOOSE_SESSION, CANCELLED);
            }
            if (now.isBefore(session.getStartsAt())) {
                return new At(WAITING, null);
            }
        }
        return new At(SPEAKING, null);
    }
}
