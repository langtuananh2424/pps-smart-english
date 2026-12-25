package com.pps.smartenglish.commerce.service;

import com.pps.smartenglish.catalog.api.CourseOutlineReader;
import com.pps.smartenglish.catalog.api.CourseOutlineReader.CourseSummary;
import com.pps.smartenglish.commerce.domain.Product;
import com.pps.smartenglish.commerce.dto.OrderView.CourseRef;
import com.pps.smartenglish.commerce.repository.EnrollmentRepository;
import com.pps.smartenglish.commerce.repository.OrderItemRepository;
import com.pps.smartenglish.shared.error.ApiException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** FR-COM-08: khóa mở kèm đang bán của gói và kiểm tra lựa chọn của học viên. Chỉ khóa tự học đã xuất bản được mở kèm (D-258). */
@Component
class BonusSelection {

    private final CourseOutlineReader courses;
    private final OrderItemRepository items;
    private final EnrollmentRepository enrollments;

    BonusSelection(CourseOutlineReader courses, OrderItemRepository items, EnrollmentRepository enrollments) {
        this.courses = courses;
        this.items = items;
        this.enrollments = enrollments;
    }

    /** Khóa tự học đã xuất bản trong các gói, theo id. Khóa đổi sang có lớp sau khi cài thì bị loại. */
    Map<Long, CourseRef> published(Collection<Product> products) {
        var ids = products.stream().flatMap(p -> {
            var all = new ArrayList<>(p.bonusCourseIds(Product.INCLUDED));
            all.addAll(p.bonusCourseIds(Product.CHOICE));
            return all.stream();
        }).collect(Collectors.toSet());
        return courses.summaries(ids).values().stream().filter(c -> "PUBLISHED".equals(c.status()) && !"CLASS_BASED".equals(c.deliveryMode()))
                .collect(Collectors.toMap(CourseSummary::id, c -> new CourseRef(c.id(), c.slug(), c.title())));
    }

    /** productId -> khóa mở kèm sẽ chụp lên đơn (mở sẵn + đã chọn, trừ khóa chính). */
    Map<Long, Set<Long>> resolve(long userId, List<Product> products, Map<Long, List<Long>> choices, Instant now) {
        Map<Long, Product> byId = products.stream().collect(Collectors.toMap(Product::getId, Function.identity()));
        if (!byId.keySet().containsAll(choices.keySet())) {
            throw invalid("bonus_choice_invalid");
        }
        var available = published(products);
        var mains = items.findCourses(byId.keySet()); // [productId, courseId, ...]
        Map<Long, Set<Long>> out = new LinkedHashMap<>();
        for (Product p : products) {
            List<Long> picked = choices.getOrDefault(p.getId(), List.of());
            if (new TreeSet<>(picked).size() != picked.size()) {
                throw invalid("bonus_choice_duplicated");
            }
            if (picked.size() > p.getBonusChoiceMax()) {
                throw invalid("bonus_choice_too_many");
            }
            var allowed = p.bonusCourseIds(Product.CHOICE);
            for (Long courseId : picked) {
                if (!allowed.contains(courseId) || !available.containsKey(courseId)) {
                    throw invalid("bonus_choice_invalid");
                }
                if (unlimited(userId, courseId, now)) {
                    throw invalid("bonus_choice_unlimited");
                }
            }
            Set<Long> snapshot = new TreeSet<>(picked);
            p.bonusCourseIds(Product.INCLUDED).stream().filter(available::containsKey).forEach(snapshot::add);
            mains.stream().filter(r -> r[0].equals(p.getId())).forEach(r -> snapshot.remove((Long) r[1]));
            out.put(p.getId(), snapshot);
        }
        return out;
    }

    private boolean unlimited(long userId, long courseId, Instant now) {
        return enrollments.findByUserIdAndCourseId(userId, courseId)
                .filter(e -> e.isActiveAt(now) && e.getExpiresAt() == null).isPresent();
    }

    private static ApiException invalid(String code) {
        return ApiException.invalid("bonusChoices", code);
    }
}
