package com.pps.smartenglish.auth.service;

import com.pps.smartenglish.auth.repository.AccessRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Kiểm tra quyền hiệu lực của một người (FR-ADM-04), đọc từ DB mỗi lần. */
@Service
public class PermissionService {

    /** Thứ tự ưu tiên khi cần một role duy nhất để hiển thị (trường role trong response). */
    static final List<String> DISPLAY_ORDER = List.of("ADMIN", "DIRECTOR", "TRAINING_MANAGER", "EDITOR", "ACCOUNTANT",
            "SUPPORT", "TEACHER", "ASSISTANT", "STUDENT");

    private static final Set<String> TEACHING = Set.of("TEACHER", "ASSISTANT");

    private final AccessRepository access;
    private final Clock clock;

    PermissionService(AccessRepository access, Clock clock) {
        this.access = access;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public boolean has(long userId, String permission) {
        return effective(userId).contains(permission);
    }

    @Transactional(readOnly = true)
    public boolean hasAny(long userId, String... permissions) {
        var eff = effective(userId);
        for (String p : permissions) {
            if (eff.contains(p)) {
                return true;
            }
        }
        return false;
    }

    @Transactional(readOnly = true)
    public Set<String> effective(long userId) {
        return Set.copyOf(access.effectivePermissions(userId, Instant.now(clock)));
    }

    @Transactional(readOnly = true)
    public List<String> roleCodes(long userId) {
        return access.roleCodesOf(userId);
    }

    /** Có vai trò nhân sự, hoặc là học viên được cấp riêng thêm quyền ngoài quyền học: không được xử lý như học viên thường. */
    @Transactional(readOnly = true)
    public boolean isStaff(long userId) {
        return !staffAmong(List.of(userId)).isEmpty();
    }

    /** Trong userIds, những người isStaff; hai truy vấn cho cả danh sách. */
    @Transactional(readOnly = true)
    public Set<Long> staffAmong(Collection<Long> userIds) {
        if (userIds.isEmpty()) {
            return Set.of();
        }
        Set<Long> staff = new HashSet<>();
        for (Object[] r : access.roleCodesOfUsers(userIds)) {
            if (!"STUDENT".equals(r[1])) {
                staff.add(((Number) r[0]).longValue());
            }
        }
        for (Object[] r : access.effectivePermissionsOfUsers(userIds, Instant.now(clock))) {
            if (!"learn.access".equals(r[1])) {
                staff.add(((Number) r[0]).longValue());
            }
        }
        return staff;
    }

    /** D-250: giáo viên, trợ giảng chỉ thấy email học viên đã che, trừ khi một role khác của họ tự có student.view. */
    @Transactional(readOnly = true)
    public boolean seesMaskedStudentEmail(long userId) {
        return roleCodes(userId).stream().anyMatch(TEACHING::contains)
                && TEACHING.containsAll(access.roleCodesGranting(userId, "student.view"));
    }

    /** Role ưu tiên cao nhất của người này; không có role nào thì STUDENT. */
    @Transactional(readOnly = true)
    public String primaryRole(long userId) {
        var codes = roleCodes(userId);
        return DISPLAY_ORDER.stream().filter(codes::contains).findFirst().orElse("STUDENT");
    }

    /** Role ưu tiên cao nhất kèm tên hiển thị lưu trong bảng roles (name null nếu không có dòng role, vd. STUDENT mặc định). */
    public record PrimaryRole(String code, String name) {}

    @Transactional(readOnly = true)
    public PrimaryRole primaryRoleWithName(long userId) {
        Map<String, String> names = new HashMap<>();
        for (Object[] r : access.roleNamesOf(userId)) {
            names.put((String) r[0], (String) r[1]);
        }
        String code = DISPLAY_ORDER.stream().filter(names::containsKey).findFirst().orElse("STUDENT");
        return new PrimaryRole(code, names.get(code));
    }
}
