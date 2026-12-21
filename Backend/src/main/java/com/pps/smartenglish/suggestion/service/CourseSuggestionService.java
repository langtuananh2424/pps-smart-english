package com.pps.smartenglish.suggestion.service;

import com.pps.smartenglish.catalog.domain.Course;
import com.pps.smartenglish.catalog.service.CourseStatsService;
import com.pps.smartenglish.catalog.service.CourseStatsService.Stats;
import com.pps.smartenglish.placement.service.CourseRecommender;
import com.pps.smartenglish.profile.dto.QaDtos.QaAnswers;
import com.pps.smartenglish.profile.dto.QaDtos.QaRequest;
import com.pps.smartenglish.profile.dto.QaDtos.Skill;
import com.pps.smartenglish.profile.service.QaContentService;
import com.pps.smartenglish.profile.service.QaService;
import com.pps.smartenglish.shared.ratelimit.RateLimiter;
import com.pps.smartenglish.suggestion.config.SuggestionProperties;
import com.pps.smartenglish.suggestion.dto.SuggestionDtos.Basis;
import com.pps.smartenglish.suggestion.dto.SuggestionDtos.CourseCard;
import com.pps.smartenglish.suggestion.dto.SuggestionDtos.CourseSuggestion;
import com.pps.smartenglish.suggestion.dto.SuggestionDtos.SkillCourse;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR-GOAL-03, D-56: khóa chính và lộ trình các khóa kế tiếp tới band mục tiêu; D-229: khóa thêm cho kỹ năng yếu. */
@Service
public class CourseSuggestionService {

    private static final Duration WINDOW = Duration.ofHours(1);

    private final List<BandSource> sources;
    private final CourseRecommender recommender;
    private final CourseStatsService stats;
    private final QaService qa;
    private final SuggestionProperties props;
    private final QaContentService qaContent;
    private final RateLimiter limiter;
    private final SkillCourseAdvisor advisor;

    CourseSuggestionService(List<BandSource> sources, CourseRecommender recommender, CourseStatsService stats, QaService qa,
                            SuggestionProperties props, QaContentService qaContent, RateLimiter limiter,
                            SkillCourseAdvisor advisor) {
        this.advisor = advisor;
        this.sources = sources;
        this.recommender = recommender;
        this.stats = stats;
        this.qa = qa;
        this.props = props;
        this.qaContent = qaContent;
        this.limiter = limiter;
    }

    /** Band từ nguồn đầu tiên có dữ liệu (placement trước, tự đánh giá sau); target từ Q&A đã lưu. */
    @Transactional(readOnly = true)
    public CourseSuggestion forUser(long userId) {
        var answers = qa.answers(userId);
        BigDecimal target = answers.map(QaAnswers::targetBand).orElse(null);
        List<Skill> wanted = answers.map(QaAnswers::skills).orElse(List.of());
        return sources.stream().map(s -> s.read(userId)).flatMap(Optional::stream).findFirst()
                .map(r -> build(r.basis(), r.band(), target, r.skillBands(), wanted))
                .orElseGet(() -> new CourseSuggestion(Basis.NONE, null, target, null, List.of()));
    }

    /** Khách làm Q&A: tính từ câu trả lời, không lưu gì. Giới hạn theo IP vì endpoint công khai. */
    @Transactional(readOnly = true)
    public CourseSuggestion forGuest(QaRequest req, String ip) {
        limiter.requireHit("suggestion:ip:" + ip, props.guestIpLimit(), WINDOW, "suggestion:ip:" + ip);
        QaAnswers a = QaService.normalize(req);
        return build(Basis.SELF_LEVEL, qaContent.bandOf(a.selfLevel()), a.targetBand(), Map.of(), a.skills());
    }

    private CourseSuggestion build(Basis basis, BigDecimal band, BigDecimal target, Map<String, BigDecimal> measured,
                                   List<Skill> wanted) {
        List<Course> ranged = recommender.ranged();
        var plan = CourseRecommender.plan(ranged, band, target);
        List<Course> main = new ArrayList<>();
        plan.ifPresent(p -> {
            main.add(p.primary());
            main.addAll(p.path());
        });
        Set<Long> taken = new HashSet<>(main.stream().map(Course::getId).toList());
        var advice = advisor.advise(ranged, taken, band, measured, wanted == null ? List.of() : wanted);

        List<Long> ids = new ArrayList<>(taken);
        advice.forEach(a -> ids.add(a.course().getId()));
        var byCourse = stats.of(ids);
        List<CourseCard> cards = main.stream().map(c -> card(c, CourseStatsService.of(c.getId(), byCourse))).toList();
        List<SkillCourse> extra = advice.stream()
                .map(a -> new SkillCourse(card(a.course(), CourseStatsService.of(a.course().getId(), byCourse)),
                        a.comprehensive(), a.needs()))
                .toList();
        return cards.isEmpty()
                ? new CourseSuggestion(basis, band, target, null, List.of(), extra)
                : new CourseSuggestion(basis, band, target, cards.get(0), cards.subList(1, cards.size()), extra);
    }

    private static CourseCard card(Course c, Stats s) {
        return new CourseCard(c.getId(), c.getSlug(), c.getTitle(), c.getBandFrom(), c.getBandTo(), s.trialLessonCount(),
                s.priceFromVnd());
    }
}
