package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.catalog.domain.ContentStatus;
import com.pps.smartenglish.catalog.domain.Course;
import com.pps.smartenglish.catalog.repository.CourseRepository;
import com.pps.smartenglish.catalog.domain.PracticeSkill;
import com.pps.smartenglish.placement.dto.PlacementDtos.CourseRef;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * FR-GOAL-03, D-56: khóa PUBLISHED có band_from <= band < band_to. Band vượt mọi dải thì gợi khóa có band_to lớn nhất;
 * không khóa nào khớp thì rỗng. Nguồn band (placement hay trình độ tự đánh giá) do caller quyết định.
 * Gợi ý theo band tổng chỉ xét khóa toàn diện (không gắn kỹ năng, D-247); khóa luyện kỹ năng chỉ ra qua {@link #skillCourse}.
 */
@Component
public class CourseRecommender {

    /** primary là khóa phù hợp; path là các khóa kế tiếp sau primary, tới khóa có band_to >= band mục tiêu. */
    public record Plan(Course primary, List<Course> path) {}

    private final CourseRepository courses;

    CourseRecommender(CourseRepository courses) {
        this.courses = courses;
    }

    @Transactional(readOnly = true)
    public Optional<CourseRef> recommend(BigDecimal band) {
        return recommend(ranged(), band);
    }

    static Optional<CourseRef> recommend(List<Course> ranged, BigDecimal band) {
        return plan(ranged, band, null).map(p -> new CourseRef(p.primary().getId(), p.primary().getSlug(), p.primary().getTitle()));
    }

    /** targetBand null hoặc đã nằm trong dải của primary thì path rỗng. */
    @Transactional(readOnly = true)
    public Optional<Plan> plan(BigDecimal band, BigDecimal targetBand) {
        return plan(ranged(), band, targetBand);
    }

    /** Một lần đọc cho cả gợi ý theo band tổng lẫn theo kỹ năng; skills nạp theo lô (@BatchSize) nên cần transaction. */
    @Transactional(readOnly = true)
    public List<Course> ranged() {
        return courses.findByStatusAndBandFromIsNotNullOrderByBandFromAscIdAsc(ContentStatus.PUBLISHED);
    }

    /** ranged: kết quả {@link #ranged()}; chỉ khóa toàn diện được xét. */
    public static Optional<Plan> plan(List<Course> ranged, BigDecimal band, BigDecimal targetBand) {
        List<Course> comprehensive = ranged.stream().filter(Course::isComprehensive).toList();
        return comprehensive.stream().filter(c -> contains(c, band)).findFirst()
                .or(() -> comprehensive.stream().max(Comparator.comparing(Course::getBandTo)).filter(c -> band.compareTo(c.getBandTo()) >= 0))
                .map(primary -> new Plan(primary, pathAfter(comprehensive, primary, targetBand)));
    }

    /** D-229: khóa luyện kỹ năng skill có dải chứa band (đầu vào <= band < đầu ra); khóa nhiều kỹ năng cũng tính. */
    public static Optional<Course> skillCourse(List<Course> ranged, PracticeSkill skill, BigDecimal band) {
        return ranged.stream().filter(c -> c.getSkills().contains(skill) && contains(c, band)).findFirst();
    }

    private static boolean contains(Course c, BigDecimal band) {
        return c.getBandFrom().compareTo(band) <= 0 && band.compareTo(c.getBandTo()) < 0;
    }

    private static List<Course> pathAfter(List<Course> ranged, Course primary, BigDecimal target) {
        List<Course> path = new ArrayList<>();
        if (target == null) {
            return path;
        }
        Course last = primary;
        for (Course c : ranged.subList(ranged.indexOf(primary) + 1, ranged.size())) {
            if (last.getBandTo().compareTo(target) >= 0) {
                break;
            }
            path.add(c);
            last = c;
        }
        return path;
    }
}
