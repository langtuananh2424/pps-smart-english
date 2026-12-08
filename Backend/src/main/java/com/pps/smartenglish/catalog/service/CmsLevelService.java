package com.pps.smartenglish.catalog.service;

import com.pps.smartenglish.catalog.domain.ContentStatus;
import com.pps.smartenglish.catalog.domain.CourseLevel;
import com.pps.smartenglish.catalog.dto.CmsDtos.CreateLevel;
import com.pps.smartenglish.catalog.dto.CmsDtos.LevelView;
import com.pps.smartenglish.catalog.dto.CmsDtos.PatchLevel;
import com.pps.smartenglish.catalog.repository.CourseLevelRepository;
import com.pps.smartenglish.catalog.repository.CourseRepository;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.persistence.CmsWrites;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** CMS cho Level. course_id không đổi sau khi tạo. */
@Service
public class CmsLevelService {

    private static final String CODE_TAKEN = "level_code_taken";

    private final CourseLevelRepository levels;
    private final CourseRepository courses;
    private final CmsWrites writes;
    private final AuditRecorder audit;
    private final ContentTreeDeleter deleter;

    CmsLevelService(CourseLevelRepository levels, CourseRepository courses, CmsWrites writes,
                    AuditRecorder audit, ContentTreeDeleter deleter) {
        this.deleter = deleter;
        this.audit = audit;
        this.levels = levels;
        this.courses = courses;
        this.writes = writes;
    }

    @Transactional
    public LevelView create(long courseId, CreateLevel req) {
        if (!courses.existsById(courseId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "course_not_found", "Không tìm thấy khóa học");
        }
        String code = req.code().strip();
        if (levels.existsByCourseIdAndCode(courseId, code)) {
            throw taken();
        }
        var after = view(writes.save(levels, new CourseLevel(courseId, code, req.title().strip(),
                req.sortOrder() == null ? 0 : req.sortOrder()), CODE_TAKEN, "Mã level đã được dùng trong khóa này"));
        audit.record("CREATE", "LEVEL", after.id(), null, after);
        return after;
    }

    @Transactional
    public LevelView patch(long id, PatchLevel req) {
        CourseLevel level = find(id);
        var before = view(level);
        if (req.code() != null) {
            String code = req.code().strip();
            if (levels.existsByCourseIdAndCodeAndIdNot(level.getCourseId(), code, id)) {
                throw taken();
            }
            level.setCode(code);
        }
        if (req.title() != null) {
            level.setTitle(req.title().strip());
        }
        if (req.sortOrder() != null) {
            level.setSortOrder(req.sortOrder());
        }
        var after = view(writes.save(levels, level, CODE_TAKEN, "Mã level đã được dùng trong khóa này"));
        audit.record("UPDATE", "LEVEL", id, before, after);
        return after;
    }

    /** Xóa cả nhánh; 409 has_dependents nếu có lượt làm bài, gói bán... trong nhánh. */
    @Transactional
    public void delete(long id) {
        deleter.delete(ContentRoot.LEVEL, id, view(find(id)));
    }

    /** Idempotent. Xuất bản level không tự xuất bản topic con; level DRAFT thì topic con có PUBLISHED cũng chưa hiện. */
    @Transactional
    public LevelView setPublished(long id, boolean published) {
        CourseLevel level = find(id);
        var before = view(level);
        level.setStatus(published ? ContentStatus.PUBLISHED : ContentStatus.DRAFT);
        var after = view(writes.save(levels, level, CODE_TAKEN, "Mã level đã được dùng trong khóa này"));
        audit.record(published ? "PUBLISH" : "UNPUBLISH", "LEVEL", id, before, after);
        return after;
    }

    private CourseLevel find(long id) {
        return levels.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "level_not_found", "Không tìm thấy level"));
    }

    private static ApiException taken() {
        return new ApiException(HttpStatus.CONFLICT, CODE_TAKEN, "Mã level đã được dùng trong khóa này");
    }

    static LevelView view(CourseLevel l) {
        return new LevelView(l.getId(), l.getCourseId(), l.getCode(), l.getTitle(), l.getSortOrder(), l.getStatus());
    }
}
