package com.pps.smartenglish.catalog.service;

import com.pps.smartenglish.catalog.domain.CourseCategory;
import com.pps.smartenglish.catalog.dto.CategoryDtos.CategoryView;
import com.pps.smartenglish.catalog.dto.CategoryDtos.CreateCategory;
import com.pps.smartenglish.catalog.dto.CategoryDtos.PatchCategory;
import com.pps.smartenglish.catalog.repository.CourseCategoryRepository;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.persistence.CmsWrites;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** D-228, FR-ADM-01: admin quản lý danh mục khóa. Danh mục còn khóa thì không xóa được. */
@Service
public class CmsCategoryService {

    /** Danh mục ít, không phân trang; chặn để màn và bộ lọc không phình. */
    static final int MAX_CATEGORIES = 50;
    private static final String NAME_TAKEN = "category_name_taken";
    private static final String TARGET = "COURSE_CATEGORY";

    private final CourseCategoryRepository categories;
    private final CmsWrites writes;
    private final AuditRecorder audit;

    CmsCategoryService(CourseCategoryRepository categories, CmsWrites writes, AuditRecorder audit) {
        this.categories = categories;
        this.writes = writes;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<CategoryView> list() {
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : categories.courseCounts()) {
            counts.put((Long) row[0], (Long) row[1]);
        }
        return categories.findAllByOrderBySortOrderAscIdAsc().stream()
                .map(c -> view(c, counts.getOrDefault(c.getId(), 0L))).toList();
    }

    @Transactional
    public CategoryView create(CreateCategory req) {
        if (categories.count() >= MAX_CATEGORIES) {
            throw ApiException.validation("name", "Tối đa " + MAX_CATEGORIES + " danh mục");
        }
        String name = req.name().strip();
        requireFreeName(name, null);
        int order = req.sortOrder() != null ? req.sortOrder() : (int) Math.min(categories.count() + 1, 10000);
        var saved = writes.save(categories, new CourseCategory(name, order), NAME_TAKEN, "Tên danh mục đã có");
        var after = view(saved, 0);
        audit.record("CREATE", TARGET, saved.getId(), null, after);
        return after;
    }

    @Transactional
    public CategoryView patch(long id, PatchCategory req) {
        CourseCategory c = find(id);
        long used = categories.countCourses(id);
        var before = view(c, used);
        if (req.name() != null) {
            String name = req.name().strip();
            requireFreeName(name, id);
            c.setName(name);
        }
        if (req.sortOrder() != null) {
            c.setSortOrder(req.sortOrder());
        }
        var after = view(writes.save(categories, c, NAME_TAKEN, "Tên danh mục đã có"), used);
        audit.record("UPDATE", TARGET, id, before, after);
        return after;
    }

    /** 409 category_in_use khi còn khóa (kể cả bản nháp) thuộc danh mục. */
    @Transactional
    public void delete(long id) {
        CourseCategory c = find(id);
        long used = categories.countCourses(id);
        if (used > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "category_in_use",
                    "Danh mục còn " + used + " khóa, hãy chuyển các khóa sang danh mục khác trước");
        }
        var before = view(c, 0);
        writes.delete(categories, c);
        audit.record("DELETE", TARGET, id, before, null);
    }

    /** Danh mục cho khóa mới: id gửi lên, hoặc danh mục đứng đầu khi không gửi (D-247). */
    @Transactional(readOnly = true)
    public long resolveForCourse(Long requested) {
        if (requested != null) {
            return require(requested);
        }
        return categories.findFirstByOrderBySortOrderAscIdAsc().map(CourseCategory::getId)
                .orElseThrow(() -> ApiException.validation("categoryId", "Chưa có danh mục khóa, hãy tạo danh mục trước"));
    }

    @Transactional(readOnly = true)
    public long require(long id) {
        if (!categories.existsById(id)) {
            throw ApiException.validation("categoryId", "Không tìm thấy danh mục");
        }
        return id;
    }

    private void requireFreeName(String name, Long id) {
        if (categories.nameTaken(name, id)) {
            throw new ApiException(HttpStatus.CONFLICT, NAME_TAKEN, "Tên danh mục đã có");
        }
    }

    private CourseCategory find(long id) {
        return categories.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "category_not_found", "Không tìm thấy danh mục"));
    }

    private static CategoryView view(CourseCategory c, long courseCount) {
        return new CategoryView(c.getId(), c.getName(), c.getSortOrder(), courseCount);
    }
}
