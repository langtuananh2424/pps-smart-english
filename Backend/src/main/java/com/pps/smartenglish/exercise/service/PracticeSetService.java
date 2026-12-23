package com.pps.smartenglish.exercise.service;

import com.pps.smartenglish.catalog.repository.CourseRepository;
import com.pps.smartenglish.commerce.api.EnrolledCourse;
import com.pps.smartenglish.commerce.api.EnrollmentReader;
import com.pps.smartenglish.commerce.service.EnrollmentAccess;
import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.dto.PracticeSetDtos.LearnerItem;
import com.pps.smartenglish.exercise.dto.PracticeSetDtos.Mine;
import com.pps.smartenglish.exercise.dto.PracticeSetDtos.TopicTag;
import com.pps.smartenglish.exercise.repository.PracticeSetRepository;
import com.pps.smartenglish.exercise.repository.QuestionBankRepository;
import com.pps.smartenglish.exercise.repository.QuestionRepository;
import com.pps.smartenglish.lms.api.LessonProgressReader;
import com.pps.smartenglish.lms.api.TrialCourse;
import com.pps.smartenglish.media.service.MediaService;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** D-187 (FR-EX-07): danh sách đề luyện tập đã xuất bản của một khóa cho học viên. Bắt đầu lượt đi qua POST /api/banks/{id}/attempts. */
@Service
public class PracticeSetService {

    private final CourseRepository courses;
    private final EnrollmentReader myEnrollments;
    private final LessonProgressReader progress;
    private final EnrollmentAccess enrollments;
    private final PracticeSetRepository sets;
    private final QuestionBankRepository banks;
    private final QuestionRepository questions;
    private final MediaService media;

    PracticeSetService(CourseRepository courses, EnrollmentReader myEnrollments, LessonProgressReader progress,
                       EnrollmentAccess enrollments, PracticeSetRepository sets, QuestionBankRepository banks,
                       QuestionRepository questions, MediaService media) {
        this.courses = courses;
        this.myEnrollments = myEnrollments;
        this.progress = progress;
        this.enrollments = enrollments;
        this.sets = sets;
        this.banks = banks;
        this.questions = questions;
        this.media = media;
    }

    @Transactional(readOnly = true)
    public List<LearnerItem> list(long userId, long courseId, String skill, Long topicId) {
        courses.findById(courseId).filter(c -> "PUBLISHED".equals(c.getStatus()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "course_not_found", "Không tìm thấy khóa học"));
        // cùng luật xem khóa với ExerciseStatsService: có enrollment (kể cả hết hạn) hoặc đã học thử khóa
        boolean access = Stream.concat(myEnrollments.myCourses(userId).stream().map(EnrolledCourse::courseId),
                progress.trialCourses(userId).stream().map(TrialCourse::courseId)).anyMatch(id -> id == courseId);
        if (!access) {
            throw new ApiException(HttpStatus.FORBIDDEN, "course_access_denied", "Bạn chưa có quyền với khóa học này");
        }
        var ids = sets.publishedOfCourse(courseId, skill == null || skill.isBlank() ? null : CmsPracticeSetService.parseSkill(skill), topicId);
        if (ids.isEmpty()) {
            return List.of();
        }
        boolean purchased = enrollments.hasCourseAccess(userId, courseId);
        var rows = banks.findAllById(ids);
        var counts = CmsPracticeSetService.counts(questions.countByBankIds(ids));
        var thumbs = media.files(rows.stream().map(QuestionBank::getThumbnailAssetId).filter(Objects::nonNull).toList());
        Map<Long, List<TopicTag>> topics = new HashMap<>();
        sets.topicsOfCourse(ids, courseId).forEach(r -> topics.computeIfAbsent(((Number) r[0]).longValue(), k -> new ArrayList<>())
                .add(new TopicTag(((Number) r[1]).longValue(), (String) r[2])));
        Map<Long, Object[]> stats = new HashMap<>();
        sets.myStats(userId, ids).forEach(r -> stats.put(((Number) r[0]).longValue(), r));
        var open = CmsPracticeSetService.counts(sets.myOpen(userId, ids));
        return ids.stream().map(id -> rows.stream().filter(b -> b.getId().equals(id)).findFirst().orElseThrow()).map(b -> {
            var s = stats.get(b.getId());
            var mine = new Mine(s == null ? 0 : ((Number) s[1]).longValue(),
                    s == null || s[2] == null ? null : (int) Math.round(((Number) s[2]).doubleValue()), open.get(b.getId()));
            var thumb = b.getThumbnailAssetId() == null ? null : thumbs.get(b.getThumbnailAssetId());
            boolean trialOpen = b.isTrial() && !QuestionBank.EXAM.equals(b.getMode()); // D-35: bài thi không học thử
            return new LearnerItem(b.getId(), b.getTitle(), b.getDescription(), b.getSkill(), b.getLevel(), thumb == null ? null : thumb.url(),
                    counts.getOrDefault(b.getId(), 0L), b.isTrial(), b.getMode(), b.getTimeLimitSec(), !purchased && !trialOpen,
                    topics.getOrDefault(b.getId(), List.of()), mine);
        }).toList();
    }
}
