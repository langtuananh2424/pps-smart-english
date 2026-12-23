package com.pps.smartenglish.classroom.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** FR-CLS-01..04. */
public final class ClassDtos {

    private ClassDtos() {}

    private static final String MODE = "ONLINE|OFFLINE";

    public record CreateClass(
            @NotNull(message = "{class_course_required}") Long courseId,
            @NotBlank(message = "{class_name_required}") @Size(max = 150, message = "{class_name_max}") String name,
            @NotNull(message = "{starts_on_required}") LocalDate startsOn,
            @NotNull(message = "{ends_on_required}") LocalDate endsOn,
            @NotNull(message = "{mode_required}") @Pattern(regexp = MODE, message = "{mode_invalid}") String mode,
            @NotNull(message = "{capacity_required}") @Min(value = 1, message = "{capacity_min}") Integer capacity) {}

    public record PatchClass(
            @Size(max = 150, message = "{class_name_max}") String name,
            LocalDate startsOn,
            LocalDate endsOn,
            @Pattern(regexp = MODE, message = "{mode_invalid}") String mode,
            @Min(value = 1, message = "{capacity_min}") Integer capacity) {}

    public record Person(Long userId, String displayName) {}

    public record ClassView(Long id, Long courseId, String courseTitle, String name, LocalDate startsOn, LocalDate endsOn,
                            String mode, int capacity, String status, long activeMembers, Person teacher,
                            Integer avgLessonPercent, int laggingCount, List<WeeklySlot> weeklySlots) {
        /** D-176: chỉ danh sách lớp của giáo viên điền; chỗ khác để null và 0. */
        public ClassView withProgress(Integer avg, int lagging) {
            return new ClassView(id, courseId, courseTitle, name, startsOn, endsOn, mode, capacity, status, activeMembers, teacher, avg, lagging,
                    weeklySlots);
        }

        /** D-244: chỉ danh sách lớp của giáo vụ điền; chỗ khác là mảng rỗng. */
        public ClassView withSlots(List<WeeklySlot> slots) {
            return new ClassView(id, courseId, courseTitle, name, startsOn, endsOn, mode, capacity, status, activeMembers, teacher,
                    avgLessonPercent, laggingCount, slots);
        }
    }

    /** Một khung giờ lặp hằng tuần theo giờ Việt Nam: dayOfWeek ISO 1 (thứ hai) đến 7 (chủ nhật), start/end dạng HH:mm. */
    public record WeeklySlot(int dayOfWeek, String start, String end) {}

    public record StaffView(Long id, Long userId, String displayName, String role, LocalDate assignedFrom, LocalDate assignedTo,
                            boolean active) {}

    public record MemberView(Long userId, String displayName, String email, String status, Instant joinedAt, Instant leftAt) {}

    /** members null khi người xem là học viên của lớp (chỉ nhân sự thấy danh sách lớp). */
    public record ClassDetail(ClassView info, List<StaffView> staff, List<MemberView> members) {}

    public record AssignMember(@NotNull(message = "{student_required}") Long userId) {}

    /** D-243: tối đa 50 học viên một lần. */
    public record BulkAssign(
            @NotNull(message = "{student_ids_required}") @Size(min = 1, max = 50, message = "{bulk_students_range}")
            List<@NotNull(message = "{student_invalid}") Long> userIds) {}

    public record BulkAssigned(long classId, int assigned, List<MemberView> members) {}

    public record TransferMember(@NotNull(message = "{target_class_required}") Long toClassId) {}

    public record AssignStaff(@NotNull(message = "{staff_user_required}") Long userId, LocalDate from, LocalDate to) {}

    public record WaitingRow(Long enrollmentId, Long userId, String displayName, String email, Long courseId, String courseTitle,
                             Instant purchasedAt, String completedClassName) {}

    /** joinedByName: người xếp/chuyển vào; leftByName: người chuyển đi/rút (null nếu còn học, đóng lớp hoặc bản ghi cũ). */
    public record HistoryRow(Long classId, String className, String status, Instant joinedAt, Instant leftAt, String joinedByName,
                             String leftByName) {}

    public record CourseOption(Long id, String title, String slug, String status) {}

    public record StaffCandidate(Long userId, String displayName, String email) {}

    public record MyWaiting(Long courseId, String courseTitle, Instant purchasedAt) {}
}
