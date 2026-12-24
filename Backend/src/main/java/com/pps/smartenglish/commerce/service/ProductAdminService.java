package com.pps.smartenglish.commerce.service;

import com.pps.smartenglish.catalog.domain.Course;
import com.pps.smartenglish.catalog.domain.CourseLevel;
import com.pps.smartenglish.catalog.repository.CourseLevelRepository;
import com.pps.smartenglish.catalog.repository.CourseRepository;
import com.pps.smartenglish.commerce.domain.Product;
import com.pps.smartenglish.commerce.dto.ProductAdminDtos.Bonus;
import com.pps.smartenglish.commerce.dto.ProductAdminDtos.Create;
import com.pps.smartenglish.commerce.dto.ProductAdminDtos.LevelOption;
import com.pps.smartenglish.commerce.dto.ProductAdminDtos.Patch;
import com.pps.smartenglish.commerce.dto.ProductAdminDtos.View;
import com.pps.smartenglish.commerce.repository.ActivationLinkRepository;
import com.pps.smartenglish.commerce.repository.OrderItemRepository;
import com.pps.smartenglish.commerce.repository.ProductRepository;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.persistence.CmsWrites;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * FR-COM-07, D-127: admin tạo, sửa, bật/tắt gói bán; số mức thời hạn của mỗi khóa do admin quyết định.
 * Đổi giá không ảnh hưởng đơn đã tạo (order_items giữ giá lúc mua). Thời hạn và lượt AI quyết định quyền lợi lúc kích hoạt,
 * nên chỉ sửa được khi chưa có đơn hoặc link nào dùng gói; muốn đổi thì tạo gói mới và tắt gói cũ.
 */
@Service
public class ProductAdminService {

    private final ProductRepository products;
    private final CourseLevelRepository levels;
    private final CourseRepository courses;
    private final OrderItemRepository orderItems;
    private final ActivationLinkRepository links;
    private final CmsWrites writes;
    private final AuditRecorder audit;

    ProductAdminService(ProductRepository products, CourseLevelRepository levels, CourseRepository courses,
                        OrderItemRepository orderItems, ActivationLinkRepository links, CmsWrites writes, AuditRecorder audit) {
        this.products = products;
        this.levels = levels;
        this.courses = courses;
        this.orderItems = orderItems;
        this.links = links;
        this.writes = writes;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<View> list() {
        Set<Long> used = new HashSet<>(orderItems.findUsedProductIds());
        used.addAll(links.findUsedProductIds());
        return products.findAllWithLevels().stream().map(p -> view(p, used.contains(p.getId()))).toList();
    }

    /** Mọi level (kể cả nháp: giá được cấu hình trước khi khóa xuất bản), xếp theo tên khóa rồi thứ tự level. Danh mục nhỏ. */
    @Transactional(readOnly = true)
    public List<LevelOption> levelOptions() {
        Map<Long, Course> byId = courses.findAll().stream().collect(Collectors.toMap(Course::getId, Function.identity()));
        return levels.findAll().stream()
                .filter(l -> byId.containsKey(l.getCourseId()))
                .sorted(Comparator.comparing((CourseLevel l) -> byId.get(l.getCourseId()).getTitle(), String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(CourseLevel::getCourseId).thenComparingInt(CourseLevel::getSortOrder).thenComparing(CourseLevel::getId))
                .map(l -> {
                    Course c = byId.get(l.getCourseId());
                    return new LevelOption(l.getId(), l.getTitle(), l.getStatus(), c.getId(), c.getTitle(), c.getStatus(),
                            c.getAiPeriod(), c.getAiPeriodQuota(), c.getDeliveryMode());
                })
                .toList();
    }

    @Transactional
    public View create(Create req) {
        List<Long> levelIds = req.levelIds() == null ? List.of() : req.levelIds().stream().distinct().toList();
        if (Product.LEVEL.equals(req.type())) {
            requireLevelProduct(req, levelIds);
        } else {
            requireAddon(req, levelIds);
        }
        var product = new Product(req.type(), req.name().strip(), req.priceVnd(), req.accessDays(), req.aiQuota(), levelIds);
        requireNoDuplicate(product, null);
        var after = view(writes.save(products, product, "product_conflict"), false);
        audit.record("CREATE", "PRODUCT", after.id(), null, after);
        return after;
    }

    @Transactional
    public View patch(long id, Patch req) {
        Product product = products.findWithLevels(List.of(id)).stream().findFirst()
                .orElseThrow(() -> ApiException.of(HttpStatus.NOT_FOUND, "product_not_found"));
        boolean inUse = inUse(id);
        var before = view(product, inUse);
        boolean changesEntitlement = (req.accessDays() != null && !req.accessDays().equals(product.getAccessDays()))
                || (req.aiQuota() != null && !req.aiQuota().equals(product.getAiQuota()));
        if (changesEntitlement && inUse) {
            throw ApiException.of(HttpStatus.CONFLICT, "product_in_use");
        }
        if (req.accessDays() != null) {
            if (Product.AI_ADDON.equals(product.getType())) {
                throw ApiException.invalid("accessDays", "addon_no_duration");
            }
            product.setAccessDays(req.accessDays());
        }
        if (req.aiQuota() != null) {
            if (Product.AI_ADDON.equals(product.getType()) && req.aiQuota() < 1) {
                throw ApiException.invalid("aiQuota", "addon_needs_quota");
            }
            product.setAiQuota(req.aiQuota());
        }
        if (req.name() != null) {
            if (req.name().isBlank()) {
                throw ApiException.invalid("name", "not_blank");
            }
            product.setName(req.name().strip());
        }
        if (req.priceVnd() != null) {
            product.setPriceVnd(req.priceVnd());
        }
        if (req.status() != null) {
            product.setStatus(req.status());
        }
        requireNoDuplicate(product, id);
        var after = view(writes.save(products, product, "product_conflict"), inUse);
        audit.record("UPDATE", "PRODUCT", id, before, after);
        return after;
    }

    /** FR-COM-08: sửa được kể cả khi gói đã có đơn vì đơn đã chụp lại danh sách. */
    @Transactional
    public View setBonus(long id, Bonus req) {
        Product product = products.findWithLevels(List.of(id)).stream().findFirst()
                .orElseThrow(() -> ApiException.of(HttpStatus.NOT_FOUND, "product_not_found"));
        if (!Product.LEVEL.equals(product.getType())) {
            throw ApiException.invalid("includedCourseIds", "bonus_level_product_only");
        }
        var all = new ArrayList<>(req.includedCourseIds());
        all.addAll(req.choiceCourseIds());
        var unique = new HashSet<>(all);
        if (unique.size() != all.size()) {
            throw ApiException.invalid("choiceCourseIds", "bonus_course_duplicated");
        }
        var found = courses.findAllById(unique);
        var mains = levels.findAllById(product.getLevelIds()).stream().map(CourseLevel::getCourseId).collect(Collectors.toSet());
        if (found.size() != unique.size() || unique.stream().anyMatch(mains::contains)
                || found.stream().anyMatch(c -> Course.CLASS_BASED.equals(c.getDeliveryMode()))) {
            throw ApiException.invalid("includedCourseIds", "bonus_course_invalid");
        }
        int choices = req.choiceCourseIds().size();
        if (choices == 0 ? req.choiceMax() != 0 : req.choiceMax() < 1 || req.choiceMax() > choices) {
            throw ApiException.invalid("choiceMax", "bonus_choice_max_invalid");
        }
        boolean inUse = inUse(id);
        var before = view(product, inUse);
        product.setBonus(req.includedCourseIds(), req.choiceCourseIds(), req.choiceMax());
        var after = view(writes.save(products, product, "product_conflict"), inUse);
        audit.record("UPDATE", "PRODUCT", id, before, after);
        return after;
    }

    private boolean inUse(long id) {
        return orderItems.existsByProductId(id) || links.existsByProductId(id);
    }

    /** Gói khóa học: đúng một level đã tồn tại, có thời hạn (không combo, D-03). */
    private void requireLevelProduct(Create req, List<Long> levelIds) {
        if (levelIds.size() != 1) {
            throw ApiException.invalid("levelIds", "level_product_one_level");
        }
        if (req.accessDays() == null) {
            throw ApiException.invalid("accessDays", "level_product_duration_required");
        }
        if (!levels.existsById(levelIds.get(0))) {
            throw ApiException.invalid("levelIds", "level_not_found");
        }
    }

    private void requireAddon(Create req, List<Long> levelIds) {
        if (!levelIds.isEmpty()) {
            throw ApiException.invalid("levelIds", "addon_no_level");
        }
        if (req.accessDays() != null) {
            throw ApiException.invalid("accessDays", "addon_no_duration");
        }
        if (req.aiQuota() == null || req.aiQuota() < 1) {
            throw ApiException.invalid("aiQuota", "addon_needs_quota");
        }
    }

    /** Một level không có hai gói đang bán cùng thời hạn. Danh mục nhỏ nên so trong bộ nhớ. */
    private void requireNoDuplicate(Product p, Long selfId) {
        if (!p.isActive() || !Product.LEVEL.equals(p.getType())) {
            return;
        }
        boolean dup = products.findActiveLevelProducts().stream()
                .anyMatch(o -> !Objects.equals(o.getId(), selfId) && o.getLevelIds().equals(p.getLevelIds())
                        && Objects.equals(o.getAccessDays(), p.getAccessDays()));
        if (dup) {
            throw ApiException.of(HttpStatus.CONFLICT, "product_duplicate");
        }
    }

    private static View view(Product p, boolean inUse) {
        return new View(p.getId(), p.getType(), p.getName(), p.getPriceVnd(), p.getAccessDays(), p.getAiQuota(), p.getStatus(),
                List.copyOf(p.getLevelIds()), inUse,
                p.bonusCourseIds(Product.INCLUDED), p.bonusCourseIds(Product.CHOICE), p.getBonusChoiceMax());
    }
}
