package com.pps.smartenglish.home.service;

import com.pps.smartenglish.catalog.api.CourseOutlineReader;
import com.pps.smartenglish.commerce.api.EnrolledCourse;
import com.pps.smartenglish.commerce.api.EnrollmentReader;
import com.pps.smartenglish.exercise.api.AttemptReader;
import com.pps.smartenglish.exercise.api.BankReader;
import com.pps.smartenglish.exercise.api.ExamBandReader;
import com.pps.smartenglish.exercise.api.TypeCount;
import com.pps.smartenglish.exercise.domain.QuestionFamily;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.home.config.ExerciseStatsProperties;
import com.pps.smartenglish.home.dto.HomeDtos.Band;
import com.pps.smartenglish.home.dto.HomeDtos.ExerciseStats;
import com.pps.smartenglish.home.dto.HomeDtos.TypeStat;
import com.pps.smartenglish.home.dto.HomeDtos.Weakest;
import com.pps.smartenglish.lms.api.LessonProgressReader;
import com.pps.smartenglish.lms.api.TrialCourse;
import com.pps.smartenglish.placement.api.PlacementBandReader;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * GET /api/me/courses/{id}/exercise-stats (D-62, D-63): thống kê bài tập luyện của một khóa, tính theo yêu cầu bằng
 * truy vấn gộp. Chỉ người có enrollment (kể cả hết hạn) hoặc đã học thử khóa mới xem được.
 */
@Service
public class ExerciseStatsService {

    private final CourseOutlineReader courses;
    private final EnrollmentReader enrollments;
    private final LessonProgressReader progress;
    private final AttemptReader attempts;
    private final BankReader banks;
    private final PlacementBandReader placements;
    private final ExerciseStatsProperties props;
    private final ExamBandReader examBands;

    ExerciseStatsService(CourseOutlineReader courses, EnrollmentReader enrollments, LessonProgressReader progress,
                         AttemptReader attempts, BankReader banks, PlacementBandReader placements,
                         ExerciseStatsProperties props, ExamBandReader examBands) {
        this.courses = courses;
        this.enrollments = enrollments;
        this.progress = progress;
        this.attempts = attempts;
        this.banks = banks;
        this.placements = placements;
        this.props = props;
        this.examBands = examBands;
    }

    @Transactional(readOnly = true)
    public ExerciseStats of(long userId, long courseId) {
        courses.published(courseId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "course_not_found", "Không tìm thấy khóa học"));
        boolean access = Stream.concat(enrollments.myCourses(userId).stream().map(EnrolledCourse::courseId),
                progress.trialCourses(userId).stream().map(TrialCourse::courseId)).anyMatch(id -> id == courseId);
        if (!access) {
            throw new ApiException(HttpStatus.FORBIDDEN, "course_access_denied", "Bạn chưa có quyền với khóa học này");
        }
        Map<String, TypeCount> done = byFamily(attempts.answerCounts(userId, List.of(courseId)));
        List<TypeStat> byType = byFamily(banks.publishedTypeCounts(courseId)).values().stream()
                .sorted(Comparator.comparing((TypeCount r) -> QuestionType.valueOf(r.type())).thenComparing(TypeCount::variant, Comparator.nullsFirst(Comparator.naturalOrder())))
                .map(r -> typeStat(r, done.get(key(r)))).toList();
        long answered = done.values().stream().mapToLong(TypeCount::total).sum();
        long correct = done.values().stream().mapToLong(TypeCount::correct).sum();
        int practiced = (int) done.values().stream().filter(r -> r.total() > 0).count();
        return new ExerciseStats((int) answered, (int) correct, percent(correct, answered), practiced, byType, weakest(byType),
                band(userId));
    }

    private static QuestionFamily familyOf(TypeCount r) {
        return QuestionType.valueOf(r.type()).family(r.variant());
    }

    private static String key(TypeCount r) {
        return r.type() + "/" + familyOf(r);
    }

    /** Gộp các biến thể cùng họ (D-193) về một dòng; variant giữ lại của biến thể đầu để sắp xếp ổn định. */
    private static Map<String, TypeCount> byFamily(List<TypeCount> rows) {
        Map<String, TypeCount> out = new LinkedHashMap<>();
        rows.forEach(r -> out.merge(key(r), r, (a, b) -> new TypeCount(a.courseId(), a.type(), a.variant(), a.total() + b.total(),
                a.correct() + b.correct())));
        return out;
    }

    private static TypeStat typeStat(TypeCount questions, TypeCount done) {
        long answered = done == null ? 0 : done.total();
        long correct = done == null ? 0 : done.correct();
        QuestionType type = QuestionType.valueOf(questions.type());
        return new TypeStat(type, familyOf(questions), questions.total(), answered, correct, percent(correct, answered));
    }

    /** Dạng đủ số câu tối thiểu có tỉ lệ đúng thấp nhất; hòa thì dạng nhiều câu hơn. */
    private Weakest weakest(List<TypeStat> byType) {
        return byType.stream().filter(t -> t.answered() > 0 && t.answered() >= props.weakMinAnswered())
                .min(Comparator.comparingInt(TypeStat::accuracy).thenComparing(Comparator.comparingLong(TypeStat::answered).reversed()))
                .map(t -> new Weakest(t.type(), t.family(), t.accuracy(), t.answered())).orElse(null);
    }

    /** D-63: band bài thi khóa gần nhất (EXAM) nếu đã thi, không thì band kiểm tra đầu vào gần nhất (PLACEMENT). */
    private Band band(long userId) {
        return examBands.latest(userId).map(l -> new Band(l.overall(), "EXAM", l.at())).orElseGet(() -> placementBand(userId));
    }

    private Band placementBand(long userId) {
        return placements.latestBand(userId).map(b -> new Band(b.overall(), "PLACEMENT", b.at())).orElse(null);
    }

    private static Integer percent(long correct, long answered) {
        return answered == 0 ? null : (int) Math.round(correct * 100.0 / answered);
    }
}
