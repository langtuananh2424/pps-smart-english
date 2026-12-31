package com.pps.smartenglish.classroom.service;

import com.pps.smartenglish.classroom.domain.Assignment;
import com.pps.smartenglish.classroom.domain.ClassMember;
import com.pps.smartenglish.classroom.domain.ClassRoom;
import com.pps.smartenglish.classroom.dto.AssignmentDtos.ProgressRow;
import com.pps.smartenglish.classroom.dto.ProgressDtos.AssignmentCounts;
import com.pps.smartenglish.classroom.dto.ProgressDtos.Attendance;
import com.pps.smartenglish.classroom.dto.ProgressDtos.ChapterTestScore;
import com.pps.smartenglish.classroom.dto.ProgressDtos.ProgressBoard;
import com.pps.smartenglish.classroom.dto.ProgressDtos.StudentProgress;
import com.pps.smartenglish.classroom.dto.ProgressDtos.Thresholds;
import com.pps.smartenglish.classroom.repository.AssignmentRepository;
import com.pps.smartenglish.classroom.repository.ClassMemberRepository;
import com.pps.smartenglish.classroom.repository.ClassReportRepository;
import com.pps.smartenglish.classroom.repository.ClassRepository;
import com.pps.smartenglish.lms.service.UnitUnlockService;
import com.pps.smartenglish.lms.service.UnitUnlockService.Position;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * FR-CLS-05: bảng tiến độ từng học viên của lớp và đánh dấu "tụt lại" theo ngưỡng giáo vụ cài cho khóa (D-124). Mỗi chỉ số được
 * gom bằng truy vấn gộp theo tập lớp, không truy vấn riêng từng lớp, học viên hay bài giao.
 */
@Service
public class ClassProgressService {

    static final String OVERDUE_ASSIGNMENT = "OVERDUE_ASSIGNMENT";
    static final String ABSENCES = "ABSENCES";
    static final String BEHIND_UNIT = "BEHIND_UNIT";
    static final String LOW_SCORE = "LOW_SCORE";
    /** Số bài giao gần nhất đưa vào bảng; đủ cho một khóa, giữ số truy vấn có hạn. */
    static final int ASSIGNMENT_WINDOW = 50;

    private final ClassAccess access;
    private final ClassMemberRepository members;
    private final ClassRepository classRepo;
    private final ClassReportRepository reports;
    private final AssignmentRepository assignments;
    private final AssignmentProgressService assignmentProgress;
    private final UnitUnlockService units;
    private final LagThresholdService thresholds;

    ClassProgressService(ClassAccess access, ClassMemberRepository members, ClassRepository classRepo, ClassReportRepository reports,
                         AssignmentRepository assignments, AssignmentProgressService assignmentProgress, UnitUnlockService units,
                         LagThresholdService thresholds) {
        this.access = access;
        this.members = members;
        this.classRepo = classRepo;
        this.reports = reports;
        this.assignments = assignments;
        this.assignmentProgress = assignmentProgress;
        this.units = units;
        this.thresholds = thresholds;
    }

    @Transactional(readOnly = true)
    public ProgressBoard board(long callerId, long classId) {
        ClassRoom room = access.requireStaff(callerId, classId);
        Gathered g = gather(List.of(room));
        long courseId = room.getCourseId();
        List<Long> ids = g.members().getOrDefault(classId, List.of());
        if (ids.isEmpty()) {
            return new ProgressBoard(classId, courseId, g.courses().get(courseId).thresholds(), 0, List.of());
        }
        Course course = g.courses().get(courseId);
        Map<Long, String> names = new HashMap<>();
        classRepo.people(ids).forEach(r -> names.put(((Number) r[0]).longValue(), (String) r[1]));
        Map<Long, String> topicTitles = new HashMap<>();
        var topicIds = ids.stream().map(id -> course.positions().get(id).topicId()).filter(t -> t != null).distinct().toList();
        if (!topicIds.isEmpty()) {
            reports.topicTitles(topicIds).forEach(r -> topicTitles.put(((Number) r[0]).longValue(), (String) r[1]));
        }
        Map<Long, List<ChapterTestScore>> chapter = new HashMap<>();
        reports.chapterTests(courseId, ids).forEach(r -> chapter.computeIfAbsent(((Number) r[0]).longValue(), k -> new ArrayList<>())
                .add(chapterScore(((Number) r[1]).longValue(), (BigDecimal) r[2], r[3] == null ? null : ((Number) r[3]).intValue())));

        int median = median(course, ids);
        List<StudentProgress> out = new ArrayList<>();
        for (Long id : ids) {
            Position pos = course.positions().get(id);
            Standing st = standing(g, room, id, median);
            Agg agg = st.agg();
            out.add(new StudentProgress(id, names.get(id), st.lessonPercent(), pos.index() + 1, pos.total(), pos.topicId(),
                    topicTitles.get(pos.topicId()), new AssignmentCounts(agg.submitted, agg.late, agg.overdue, agg.pending, agg.notPassed),
                    agg.avgPercent(), chapter.getOrDefault(id, List.of()), st.attendance(), !st.reasons().isEmpty(), st.reasons()));
        }
        return new ProgressBoard(classId, courseId, course.thresholds(), median + 1, out);
    }

    /** Tóm tắt cho danh sách lớp của giáo viên (D-176), theo id lớp: cùng quy tắc với bảng tiến độ. Người gọi tự kiểm quyền với lớp. */
    @Transactional(readOnly = true)
    public Map<Long, ClassSummary> summaries(List<ClassRoom> rooms) {
        Gathered g = gather(rooms);
        Map<Long, ClassSummary> out = new HashMap<>();
        for (ClassRoom room : rooms) {
            List<Long> ids = g.members().getOrDefault(room.getId(), List.of());
            if (ids.isEmpty()) {
                out.put(room.getId(), new ClassSummary(null, 0)); // chưa có học viên đang học
                continue;
            }
            Course course = g.courses().get(room.getCourseId());
            int median = median(course, ids);
            var students = ids.stream().map(id -> standing(g, room, id, median)).toList();
            int lagging = (int) students.stream().filter(s -> !s.reasons().isEmpty()).count();
            Integer avg = course.lessonTotal() == 0 ? null // khóa chưa có bài giảng xuất bản
                    : (int) Math.round(students.stream().mapToInt(Standing::lessonPercent).average().orElse(0));
            out.put(room.getId(), new ClassSummary(avg, lagging));
        }
        return out;
    }

    public record ClassSummary(Integer avgLessonPercent, int laggingCount) {}

    /** Phần theo khóa: ngưỡng, tổng bài giảng, bài đã học và vị trí unit của học viên các lớp thuộc khóa. */
    private record Course(Thresholds thresholds, long lessonTotal, Map<Long, Long> lessonsDone, Map<Long, Position> positions) {}

    /** members theo lớp; agg và attendance theo lớp rồi học viên. */
    private record Gathered(Map<Long, List<Long>> members, Map<Long, Course> courses, Map<Long, Map<Long, Agg>> agg,
                            Map<Long, Map<Long, Map<String, Integer>>> attendance) {}

    private record Standing(int lessonPercent, Agg agg, Attendance attendance, List<String> reasons) {}

    /** Số truy vấn chỉ phụ thuộc số khóa khác nhau, không phụ thuộc số lớp, học viên, bài giao. */
    private Gathered gather(List<ClassRoom> rooms) {
        List<Long> classIds = rooms.stream().map(ClassRoom::getId).toList();
        Map<Long, List<Long>> memberIds = new HashMap<>();
        if (!classIds.isEmpty()) {
            members.findByClassIdInAndStatus(classIds, ClassMember.ACTIVE)
                    .forEach(m -> memberIds.computeIfAbsent(m.getClassId(), k -> new ArrayList<>()).add(m.getUserId()));
        }
        Map<Long, List<ClassRoom>> byCourse = rooms.stream().collect(Collectors.groupingBy(ClassRoom::getCourseId));
        Map<Long, Course> courses = new HashMap<>();
        byCourse.forEach((courseId, list) -> {
            var ids = list.stream().flatMap(r -> memberIds.getOrDefault(r.getId(), List.of()).stream()).distinct().toList();
            Thresholds th = thresholds.get(courseId);
            if (ids.isEmpty()) {
                courses.put(courseId, new Course(th, 0, Map.of(), Map.of()));
                return;
            }
            long lessonTotal = reports.lessonTotal(courseId);
            Map<Long, Long> done = new HashMap<>();
            reports.lessonsDone(courseId, ids).forEach(r -> done.put(((Number) r[0]).longValue(), ((Number) r[1]).longValue()));
            courses.put(courseId, new Course(th, lessonTotal, done, units.positions(ids, courseId)));
        });

        var withMembers = classIds.stream().filter(memberIds::containsKey).toList();
        Map<Long, Map<Long, Agg>> agg = new HashMap<>();
        Map<Long, Map<Long, Map<String, Integer>>> attendance = new HashMap<>();
        if (withMembers.isEmpty()) {
            return new Gathered(memberIds, courses, agg, attendance);
        }
        var active = assignments.latestPerClass(withMembers, ASSIGNMENT_WINDOW).stream().filter(Assignment::isActive).toList();
        var rows = assignmentProgress.rows(active);
        for (Assignment a : active) {
            var byUser = agg.computeIfAbsent(a.getClassId(), k -> new HashMap<>());
            rows.get(a.getId()).forEach(row -> byUser.computeIfAbsent(row.userId(), k -> new Agg()).add(row));
        }
        var allIds = memberIds.values().stream().flatMap(List::stream).distinct().toList();
        reports.attendance(withMembers, allIds).forEach(r -> attendance.computeIfAbsent(((Number) r[0]).longValue(), k -> new HashMap<>())
                .computeIfAbsent(((Number) r[1]).longValue(), k -> new HashMap<>()).put((String) r[2], ((Number) r[3]).intValue()));
        return new Gathered(memberIds, courses, agg, attendance);
    }

    private static Standing standing(Gathered g, ClassRoom room, long userId, int median) {
        Course course = g.courses().get(room.getCourseId());
        Thresholds th = course.thresholds();
        Agg agg = g.agg().getOrDefault(room.getId(), Map.of()).getOrDefault(userId, new Agg());
        Attendance att = attendance(g.attendance().getOrDefault(room.getId(), Map.of()).getOrDefault(userId, Map.of()));
        Integer avg = agg.avgPercent();
        List<String> reasons = new ArrayList<>();
        if (agg.overdue >= th.overdueAssignments()) reasons.add(OVERDUE_ASSIGNMENT);
        if (att.absent() >= th.absences()) reasons.add(ABSENCES);
        if (median - course.positions().get(userId).index() >= th.unitsBehind()) reasons.add(BEHIND_UNIT);
        if (avg != null && avg < th.minAvgPercent()) reasons.add(LOW_SCORE);
        long done = course.lessonsDone().getOrDefault(userId, 0L);
        int percent = course.lessonTotal() == 0 ? 0 : (int) Math.min(100, done * 100 / course.lessonTotal());
        return new Standing(percent, agg, att, reasons);
    }

    /** Trung vị thấp của các vị trí unit (0-based): mốc "chậm hơn lớp". */
    private static int median(Course course, List<Long> ids) {
        var sorted = new ArrayList<>(ids.stream().map(id -> course.positions().get(id).index()).toList());
        Collections.sort(sorted);
        return sorted.get((sorted.size() - 1) / 2);
    }

    private static ChapterTestScore chapterScore(long topicId, BigDecimal score, Integer max) {
        Integer percent = score == null || max == null || max == 0 ? null
                : score.multiply(BigDecimal.valueOf(100)).divide(BigDecimal.valueOf(max), 0, RoundingMode.HALF_UP).intValue();
        return new ChapterTestScore(topicId, score, max, percent);
    }

    private static Attendance attendance(Map<String, Integer> counts) {
        int present = counts.getOrDefault("PRESENT", 0);
        int late = counts.getOrDefault("LATE", 0);
        int absent = counts.getOrDefault("ABSENT", 0);
        int excused = counts.getOrDefault("EXCUSED", 0);
        int denominator = present + late + absent;
        return new Attendance(present, late, absent, excused, denominator == 0 ? null : (present + late) * 100 / denominator);
    }

    /** Gom tiến độ bài giao của một học viên. */
    private static final class Agg {
        int submitted;
        int late;
        int overdue;
        int pending;
        int notPassed; // D-177: đã nộp bộ có Video mà chưa có lượt đạt, chưa tính là xong
        long percentSum;
        int scored;

        void add(ProgressRow r) {
            switch (r.status()) {
                case AssignmentProgressService.SUBMITTED -> submitted++;
                case AssignmentProgressService.LATE -> late++;
                case AssignmentProgressService.OVERDUE -> overdue++;
                case AssignmentProgressService.NOT_PASSED, AssignmentProgressService.LATE_NOT_PASSED -> notPassed++;
                default -> pending++;
            }
            if (r.attemptId() != null && r.finalScore() != null && r.maxScore() != null && r.maxScore() > 0) {
                percentSum += r.finalScore().multiply(BigDecimal.valueOf(100)).divide(BigDecimal.valueOf(r.maxScore()), 0, RoundingMode.HALF_UP).longValue();
                scored++;
            }
        }

        Integer avgPercent() {
            return scored == 0 ? null : (int) Math.round((double) percentSum / scored);
        }
    }
}
