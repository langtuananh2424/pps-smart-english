package com.pps.smartenglish.classroom.service;

import com.pps.smartenglish.classroom.domain.ClassMember;
import com.pps.smartenglish.classroom.domain.ClassRoom;
import com.pps.smartenglish.classroom.repository.ClassMemberRepository;
import com.pps.smartenglish.classroom.repository.ClassRepository;
import com.pps.smartenglish.classroom.repository.ClassSettingsRepository;
import com.pps.smartenglish.commerce.repository.EnrollmentRepository;
import com.pps.smartenglish.shared.error.Msg;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * FR-CLS-02, D-246: luật duy nhất cho việc một học viên có được xếp vào lớp (xếp lẻ và xếp hàng loạt dùng chung).
 * Kiểm theo lô: số truy vấn cố định, không phụ thuộc số học viên. Chỉ đọc, không khóa; người gọi giữ khóa lớp.
 */
@Component
class PlacementEligibility {

    /** Lý do không xếp được, kèm mã cho client và câu chưa dịch. */
    enum Reason {
        NOT_STUDENT("not_student", Msg.of("placement_not_student")),
        NOT_ELIGIBLE("not_eligible", Msg.of("placement_not_eligible")),
        ALREADY_IN_CLASS("already_in_class", Msg.of("placement_already_in_class")),
        NOT_WAITING("not_waiting", Msg.of("placement_not_waiting"));

        final String code;
        final Msg message;

        Reason(String code, Msg message) {
            this.code = code;
            this.message = message;
        }
    }

    /** people: userId → [tên hiển thị, email] của tài khoản tồn tại; rejected: chỉ người bị từ chối, theo thứ tự lý do ưu tiên. */
    record Verdict(Map<Long, String[]> people, Map<Long, Reason> rejected) {}

    private final ClassRepository classRepo;
    private final ClassMemberRepository members;
    private final EnrollmentRepository enrollments;
    private final ClassSettingsRepository settings;

    PlacementEligibility(ClassRepository classRepo, ClassMemberRepository members, EnrollmentRepository enrollments, ClassSettingsRepository settings) {
        this.classRepo = classRepo;
        this.members = members;
        this.enrollments = enrollments;
        this.settings = settings;
    }

    Verdict check(ClassRoom room, Collection<Long> userIds, Instant now) {
        Long course = room.getCourseId();
        Map<Long, String[]> people = new HashMap<>();
        classRepo.people(userIds).forEach(r -> people.put(((Number) r[0]).longValue(), new String[] {(String) r[1], (String) r[2]}));
        Set<Long> eligible = new HashSet<>(enrollments.activeUserIds(course, userIds, now));
        Set<Long> inClass = new HashSet<>();
        members.findByCourseIdAndStatusAndUserIdIn(course, ClassMember.ACTIVE, userIds).forEach(m -> inClass.add(m.getUserId()));
        // Tài khoản đã xóa luôn bị chặn; lớp đã học xong chỉ chặn khi cài đặt tắt.
        Set<Long> notWaiting = new HashSet<>(classRepo.deletedIds(userIds));
        if (!settings.findById(1).orElseThrow().isAllowReassignCompleted()) {
            members.findByCourseIdAndStatusAndUserIdIn(course, ClassMember.COMPLETED, userIds).forEach(m -> notWaiting.add(m.getUserId()));
        }
        Map<Long, Reason> rejected = new LinkedHashMap<>();
        for (Long id : userIds) {
            Reason r = !people.containsKey(id) ? Reason.NOT_STUDENT
                    : !eligible.contains(id) ? Reason.NOT_ELIGIBLE
                    : inClass.contains(id) ? Reason.ALREADY_IN_CLASS
                    : notWaiting.contains(id) ? Reason.NOT_WAITING : null;
            if (r != null) {
                rejected.put(id, r);
            }
        }
        return new Verdict(people, rejected);
    }
}
