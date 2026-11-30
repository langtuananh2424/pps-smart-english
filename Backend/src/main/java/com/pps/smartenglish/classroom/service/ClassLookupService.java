package com.pps.smartenglish.classroom.service;

import com.pps.smartenglish.classroom.domain.ClassStaff;
import com.pps.smartenglish.classroom.dto.ClassDtos.CourseOption;
import com.pps.smartenglish.classroom.dto.ClassDtos.StaffCandidate;
import com.pps.smartenglish.classroom.repository.ClassRepository;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** D-180: danh sách chọn cho form của giáo vụ (khóa có lớp, giáo viên, trợ giảng). */
@Service
public class ClassLookupService {

    private final ClassRepository classes;

    ClassLookupService(ClassRepository classes) {
        this.classes = classes;
    }

    @Transactional(readOnly = true)
    public List<CourseOption> courses() {
        return classes.classCourses().stream()
                .map(r -> new CourseOption(((Number) r[0]).longValue(), (String) r[1], (String) r[2], (String) r[3])).toList();
    }

    @Transactional(readOnly = true)
    public List<StaffCandidate> staffCandidates(String role) {
        if (!ClassStaff.TEACHER.equals(role) && !ClassStaff.ASSISTANT.equals(role)) {
            throw ApiException.validation("role", "Chỉ nhận TEACHER hoặc ASSISTANT");
        }
        return classes.staffCandidates(role).stream().map(r -> new StaffCandidate(((Number) r[0]).longValue(), (String) r[1], (String) r[2])).toList();
    }
}
