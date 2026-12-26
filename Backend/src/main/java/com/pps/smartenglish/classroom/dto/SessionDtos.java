package com.pps.smartenglish.classroom.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** FR-SES-01..04. */
public final class SessionDtos {

    private SessionDtos() {}

    private static final String MODE = "ONLINE|OFFLINE";
    private static final String STATUS = "PRESENT|ABSENT|LATE|EXCUSED";

    /** Buổi nhóm. taughtBy trống = người tạo (phải đang phụ trách lớp). repeatUntil: lặp hằng tuần đến hết ngày này. */
    public record CreateSession(
            @NotNull(message = "{starts_at_required}") Instant startsAt,
            @NotNull(message = "{ends_at_required}") Instant endsAt,
            @NotNull(message = "{mode_required}") @Pattern(regexp = MODE, message = "{mode_invalid}") String mode,
            @Size(max = 500, message = "{meeting_url_max}") String meetingUrl,
            Long taughtBy,
            LocalDate repeatUntil,
            @Size(max = 500, message = "{note_max}") String note) {}

    /** Buổi kèm 1-1 do giáo vụ xếp: một học viên của lớp với một trợ giảng của lớp. */
    public record CreateTutoring(
            @NotNull(message = "{student_required}") Long studentId,
            @NotNull(message = "{assistant_required}") Long assistantId,
            @NotNull(message = "{starts_at_required}") Instant startsAt,
            @NotNull(message = "{ends_at_required}") Instant endsAt,
            @NotNull(message = "{mode_required}") @Pattern(regexp = MODE, message = "{mode_invalid}") String mode,
            @Size(max = 500, message = "{meeting_url_max}") String meetingUrl,
            @Size(max = 500, message = "{note_max}") String note) {}

    /** note: null giữ nguyên, rỗng thì xóa ghi chú. */
    public record PatchSession(
            Instant startsAt,
            Instant endsAt,
            @Pattern(regexp = MODE, message = "{mode_invalid}") String mode,
            @Size(max = 500, message = "{meeting_url_max}") String meetingUrl,
            @Size(max = 500, message = "{note_max}") String note) {}

    /** myStatus chỉ có khi người xem là học viên; marked: buổi đã có điểm danh (không đổi được nữa). */
    public record SessionView(Long id, Long classId, String kind, Long studentId, String mode, Instant startsAt, Instant endsAt,
                              String meetingUrl, Long taughtBy, String taughtByName, String status, boolean marked, String myStatus,
                              String note, boolean changed, Instant previousStartsAt, Instant previousEndsAt) {}

    /** D-180: lịch gộp, SessionView kèm tên lớp và khóa. */
    public record ScheduleItem(Long id, Long classId, String kind, Long studentId, String mode, Instant startsAt, Instant endsAt,
                               String meetingUrl, Long taughtBy, String taughtByName, String status, boolean marked, String myStatus,
                               String note, boolean changed, Instant previousStartsAt, Instant previousEndsAt,
                               String className, String courseTitle) {
        public static ScheduleItem of(SessionView v, String className, String courseTitle) {
            return new ScheduleItem(v.id(), v.classId(), v.kind(), v.studentId(), v.mode(), v.startsAt(), v.endsAt(), v.meetingUrl(),
                    v.taughtBy(), v.taughtByName(), v.status(), v.marked(), v.myStatus(), v.note(), v.changed(), v.previousStartsAt(),
                    v.previousEndsAt(), className, courseTitle);
        }
    }

    /** B5: số buổi theo trạng thái; ratePercent null khi chưa có mẫu số. */
    public record AttendanceSummary(int present, int late, int absent, int excused, int marked, Integer ratePercent) {}

    public record MarkInput(
            @NotNull(message = "{attendee_required}") Long userId,
            @NotNull(message = "{status_required}") @Pattern(regexp = STATUS, message = "{attendance_status_invalid}") String status,
            @Size(max = 500, message = "{note_max}") String note) {}

    public record MarkRequest(@NotEmpty(message = "{marks_empty}") @Size(max = 200, message = "{marks_max}") List<@Valid MarkInput> marks) {}

    public record AttendanceRow(Long userId, String displayName, String status, Long markedBy, String markedByName, Instant markedAt,
                                String note) {}

    public record ChangeView(Long userId, String oldStatus, String newStatus, String oldNote, String newNote, Long changedBy,
                             String changedByName, Instant changedAt) {}

    public record SettingsView(int reminderMinutes, int assignmentReminderHours, boolean allowReassignCompleted) {}

    public record UpdateSettings(
            @NotNull(message = "{reminder_minutes_required}") @Min(value = 5, message = "{reminder_minutes_min}") @Max(value = 10080, message = "{reminder_minutes_max}") Integer reminderMinutes,
            @Min(value = 1, message = "{reminder_hours_min}") @Max(value = 720, message = "{reminder_hours_max}") Integer assignmentReminderHours,
            Boolean allowReassignCompleted) {}
}
