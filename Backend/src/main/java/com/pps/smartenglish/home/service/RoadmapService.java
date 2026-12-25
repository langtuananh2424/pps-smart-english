package com.pps.smartenglish.home.service;

import com.pps.smartenglish.catalog.api.CourseOutlineReader;
import com.pps.smartenglish.catalog.api.CourseOutlineReader.Lesson;
import com.pps.smartenglish.catalog.api.CourseOutlineReader.Level;
import com.pps.smartenglish.catalog.api.CourseOutlineReader.Section;
import com.pps.smartenglish.catalog.api.CourseOutlineReader.Topic;
import com.pps.smartenglish.catalog.api.FlashcardReader;
import com.pps.smartenglish.catalog.dto.FlashcardDtos;
import com.pps.smartenglish.catalog.api.SectionLayout;
import com.pps.smartenglish.exercise.api.BankReader;
import com.pps.smartenglish.exercise.api.BankReader.Bank;
import com.pps.smartenglish.home.dto.HomeDtos.BankNode;
import com.pps.smartenglish.home.dto.HomeDtos.FlashcardNode;
import com.pps.smartenglish.home.dto.HomeDtos.LessonNode;
import com.pps.smartenglish.home.dto.HomeDtos.LevelNode;
import com.pps.smartenglish.home.dto.HomeDtos.Resume;
import com.pps.smartenglish.home.dto.HomeDtos.Roadmap;
import com.pps.smartenglish.home.dto.HomeDtos.TopicNode;
import com.pps.smartenglish.lms.api.LessonProgressReader;
import com.pps.smartenglish.lms.api.LessonProgressReader.Progress;
import com.pps.smartenglish.lms.api.UnitLocks;
import com.pps.smartenglish.lms.dto.PlayableLesson;
import com.pps.smartenglish.lms.service.LessonAccessPolicy;
import com.pps.smartenglish.retention.api.XpReader;
import com.pps.smartenglish.retention.api.XpReader.XpGain;
import com.pps.smartenglish.shared.error.ApiException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * GET /api/me/courses/{id}/roadmap: cây khóa kèm tiến độ, XP và bộ bài của riêng người dùng (D-51, D-52).
 * Số truy vấn cố định (không N+1). Quyền xem hỏi lại các LessonAccessPolicy hiện có, không viết lại quy tắc.
 */
@Service
public class RoadmapService {

    private static final String PUBLISHED = "PUBLISHED";
    private static final List<String> BANK_XP_SOURCES = List.of("EXERCISE", "EXERCISE_HIGH");

    private final CourseOutlineReader outlines;
    private final LessonProgressReader progress;
    private final BankReader banks;
    private final XpReader xpReader;
    private final List<LessonAccessPolicy> policies;
    private final UnitLocks unitUnlock;
    private final FlashcardReader flashcards;

    RoadmapService(CourseOutlineReader outlines, LessonProgressReader progress, BankReader banks, XpReader xpReader,
                   List<LessonAccessPolicy> policies, UnitLocks unitUnlock, FlashcardReader flashcards) {
        this.flashcards = flashcards;
        this.outlines = outlines;
        this.progress = progress;
        this.banks = banks;
        this.xpReader = xpReader;
        this.policies = policies;
        this.unitUnlock = unitUnlock;
    }

    @Transactional(readOnly = true)
    public Roadmap of(long userId, long courseId) {
        var course = outlines.published(courseId)
                .orElseThrow(() -> ApiException.of(HttpStatus.NOT_FOUND, "course_not_found"));
        Set<Long> sequentialLocked = unitUnlock.lockedTopicIds(userId, courseId, course.sequential());
        var outline = outlines.outline(courseId);
        List<Level> lvls = outline.levels();
        List<Topic> tps = outline.topics();
        List<Lesson> lss = outline.lessons();

        Map<Long, List<Lesson>> lessonsByTopic = lss.stream().collect(Collectors.groupingBy(Lesson::topicId));
        Map<Long, Progress> done = progress.byLesson(userId, ids(lss, Lesson::id));
        Map<Long, List<Section>> sectionsByTopic = outline.sections().stream().collect(Collectors.groupingBy(Section::topicId));
        var allSets = flashcards.visibleByTopics(ids(tps, Topic::id));
        var setIds = ids(allSets, FlashcardDtos.Summary::id);
        var cardCounts = flashcards.cardCounts(setIds);
        var doneSets = flashcards.completedSetIds(userId, setIds);
        var setsByTopic = allSets.stream().collect(Collectors.groupingBy(FlashcardDtos.Summary::topicId));
        BankIndex bankIndex = indexBanks(tps, lss, sectionsByTopic.keySet());
        Map<Long, Long> xp = xpByTopic(userId, lss, bankIndex.topicOfBank());
        List<Predicate<PlayableLesson>> accessChecks = tps.isEmpty() ? List.of()
                : policies.stream().map(policy -> policy.forCourse(userId, courseId)).toList();
        Map<String, Boolean> lockMemo = new HashMap<>();

        List<LevelNode> tree = new ArrayList<>();
        for (Level lv : lvls) {
            List<TopicNode> topicNodes = new ArrayList<>();
            for (Topic t : tps) {
                if (!lv.id().equals(t.levelId())) {
                    continue;
                }
                boolean paywall = lockMemo.computeIfAbsent(lv.id() + ":" + t.freeTrial(),
                        k -> !allowed(accessChecks, t.freeTrial(), lv.id(), courseId));
                boolean sequential = !paywall && !t.freeTrial() && sequentialLocked.contains(t.id());
                boolean locked = paywall || sequential;
                String lockReason = paywall ? "PAYWALL" : sequential ? "SEQUENTIAL" : null;
                List<Lesson> topicLessons = lessonsByTopic.getOrDefault(t.id(), List.of());
                List<LessonNode> nodes = lessonNodes(topicLessons, done);
                int completed = (int) nodes.stream().filter(LessonNode::completed).count();
                var sets = setsByTopic.getOrDefault(t.id(), List.<FlashcardDtos.Summary>of());
                topicNodes.add(new TopicNode(t.id(), t.title(), t.freeTrial(), t.skill(), locked, completed, nodes.size(),
                        xp.getOrDefault(t.id(), 0L), status(locked, completed, nodes), nodes,
                        bankIndex.visibleByTopic().getOrDefault(t.id(), List.of()), lockReason,
                        SectionLayout.visible(sectionsByTopic.getOrDefault(t.id(), List.of()), topicLessons,
                                bankIndex.itemsByTopic().getOrDefault(t.id(), List.of()), sets),
                        sets.stream().map(f -> new FlashcardNode(f.id(), f.title(), cardCounts.getOrDefault(f.id(), 0),
                                doneSets.contains(f.id()))).toList()));
            }
            tree.add(new LevelNode(lv.id(), lv.code(), lv.title(), topicNodes));
        }
        return new Roadmap(tree, resume(tree));
    }

    private static boolean allowed(List<Predicate<PlayableLesson>> accessChecks, boolean freeTrial, Long levelId,
                                   long courseId) {
        var probe = new PlayableLesson(null, null, null, null, null, null, freeTrial, levelId, courseId, null, null, null, null, null);
        return accessChecks.stream().anyMatch(check -> check.test(probe));
    }

    private static List<LessonNode> lessonNodes(List<Lesson> topicLessons, Map<Long, Progress> done) {
        List<LessonNode> nodes = new ArrayList<>();
        int order = 1;
        for (Lesson l : topicLessons) {
            Progress p = done.get(l.id());
            nodes.add(new LessonNode(l.id(), l.title(), l.type(), l.durationSec(), order++,
                    p != null && p.completed(), p == null ? 0 : p.watchedSec(),
                    p == null ? 0 : p.maxPositionSec(), p == null ? null : p.updatedAt(), l.steps()));
        }
        return nodes;
    }

    /** D-59: trong topic mở, bài chưa xong có tiến độ mới nhất; không có thì bài chưa xong đầu tiên theo lộ trình. */
    private static Resume resume(List<LevelNode> tree) {
        Resume first = null;
        Resume recent = null;
        Instant recentAt = null;
        for (LevelNode lv : tree) {
            for (TopicNode t : lv.topics()) {
                if (t.locked()) {
                    continue;
                }
                for (LessonNode n : t.lessons()) {
                    if (n.completed()) {
                        continue;
                    }
                    Resume r = new Resume(n.id(), n.title(), n.order(), t.id(), t.title(), lv.id(), lv.code(), lv.title(),
                            t.completedLessons(), t.totalLessons(), n.maxPositionSec(), n.durationSec());
                    first = first == null ? r : first;
                    if (n.lastWatchedAt() != null && (recentAt == null || n.lastWatchedAt().isAfter(recentAt))) {
                        recent = r;
                        recentAt = n.lastWatchedAt();
                    }
                }
            }
        }
        return recent != null ? recent : first;
    }

    private static String status(boolean locked, int completed, List<LessonNode> nodes) {
        if (locked) {
            return "LOCKED";
        }
        if (!nodes.isEmpty() && completed == nodes.size()) {
            return "DONE";
        }
        boolean started = completed > 0 || nodes.stream().anyMatch(n -> n.watchedSec() > 0 || n.steps() && n.lastWatchedAt() != null);
        return started ? "IN_PROGRESS" : "NOT_STARTED";
    }

    /** visibleByTopic: bộ luyện tập hiển thị; topicOfBank: mọi bộ của khóa (kể cả EXAM) để cộng XP đúng topic. */
    private record BankIndex(Map<Long, List<BankNode>> visibleByTopic, Map<Long, List<Bank>> itemsByTopic,
                             Map<Long, Long> topicOfBank) {}

    /** sectionedTopics: topic đã chia phần xếp bộ theo sort_order chung với bài giảng (FR-LMS-06); topic khác giữ thứ tự id. */
    private BankIndex indexBanks(List<Topic> tps, List<Lesson> lss, Set<Long> sectionedTopics) {
        if (tps.isEmpty()) {
            return new BankIndex(Map.of(), Map.of(), Map.of());
        }
        List<Bank> all = banks.publishedCourseBanks(ids(tps, Topic::id));
        Set<Long> lessonIds = lss.stream().map(Lesson::id).collect(Collectors.toSet());
        // bộ gắn với bài chưa PUBLISHED thì ẩn (cùng quy tắc BankInfo)
        List<Bank> visible = all.stream().filter(b -> b.practice()
                && (b.lessonId() == null || lessonIds.contains(b.lessonId())))
                .sorted(Comparator.comparingInt(b -> sectionedTopics.contains(b.topicId()) ? b.sortOrder() : 0)).toList();
        Map<Long, Long> counts = visible.isEmpty() ? Map.of() : banks.questionCounts(ids(visible, Bank::id));
        Map<Long, List<BankNode>> byTopic = new LinkedHashMap<>();
        for (Bank b : visible) {
            byTopic.computeIfAbsent(b.topicId(), k -> new ArrayList<>())
                    .add(new BankNode(b.id(), b.title(), b.lessonId(), counts.getOrDefault(b.id(), 0L)));
        }
        return new BankIndex(byTopic, visible.stream().collect(Collectors.groupingBy(Bank::topicId)),
                all.stream().collect(Collectors.toMap(Bank::id, Bank::topicId)));
    }

    /** D-52: XP thực nhận, LESSON theo lessonId, EXERCISE và EXERCISE_HIGH theo bankId. */
    private Map<Long, Long> xpByTopic(long userId, List<Lesson> lss, Map<Long, Long> topicOfBank) {
        Map<Long, Long> topicOfLesson = lss.stream().collect(Collectors.toMap(Lesson::id, Lesson::topicId));
        Map<Long, Long> total = new HashMap<>();
        if (!topicOfLesson.isEmpty()) {
            sum(total, xpReader.gains(userId, List.of("LESSON"), topicOfLesson.keySet()),
                    topicOfLesson);
        }
        if (!topicOfBank.isEmpty()) {
            sum(total, xpReader.gains(userId, BANK_XP_SOURCES, topicOfBank.keySet()), topicOfBank);
        }
        return total;
    }

    private static void sum(Map<Long, Long> total, Collection<XpGain> events, Map<Long, Long> topicOfRef) {
        events.forEach(e -> total.merge(topicOfRef.get(e.refId()), (long) e.xp(), Long::sum));
    }

    private static <T> List<Long> ids(Collection<T> items, Function<T, Long> id) {
        return items.stream().map(id).toList();
    }
}
