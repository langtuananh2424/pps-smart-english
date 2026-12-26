package com.pps.smartenglish.classroom.service;

import com.pps.smartenglish.classroom.domain.ClassMember;
import com.pps.smartenglish.classroom.domain.ClassRoom;
import com.pps.smartenglish.classroom.dto.ClassDtos.BulkAssigned;
import com.pps.smartenglish.classroom.dto.ClassDtos.MemberView;
import com.pps.smartenglish.classroom.repository.ClassMemberRepository;
import com.pps.smartenglish.commerce.repository.EnrollmentRepository;
import com.pps.smartenglish.retention.service.NotificationService;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.config.AfterCommit;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.error.ErrorMessages;
import com.pps.smartenglish.shared.persistence.CmsWrites;
import com.pps.smartenglish.shared.web.EmailMask;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * FR-CLS-03, D-243: xếp nhiều học viên cùng khóa vào một lớp, toàn bộ hoặc không. Khóa dòng lớp một lần, kiểm hết mọi người
 * bằng truy vấn theo lô rồi mới ghi; có lỗi thì 409 bulk_rejected, không ghi ai. Unique live_key vẫn chốt nếu có race.
 */
@Service
public class ClassBulkService {

    public static final String REJECTED = "bulk_rejected";

    private final ClassService classes;
    private final ClassMemberRepository members;
    private final PlacementEligibility eligibility;
    private final EnrollmentRepository enrollments;
    private final NotificationService notifications;
    private final CmsWrites writes;
    private final AuditRecorder audit;
    private final ErrorMessages errorMessages;

    ClassBulkService(ClassService classes, ClassMemberRepository members, PlacementEligibility eligibility, EnrollmentRepository enrollments,
                     NotificationService notifications, CmsWrites writes, AuditRecorder audit, ErrorMessages errorMessages) {
        this.classes = classes;
        this.members = members;
        this.eligibility = eligibility;
        this.enrollments = enrollments;
        this.notifications = notifications;
        this.writes = writes;
        this.audit = audit;
        this.errorMessages = errorMessages;
    }

    @Transactional
    public BulkAssigned assign(long callerId, long classId, List<Long> userIds) {
        List<Long> ids = new ArrayList<>(new LinkedHashSet<>(userIds)); // trùng id thì gộp
        ClassRoom room = classes.lock(classId);
        ClassService.requireOpen(room);
        Instant now = classes.now();
        long seatsLeft = Math.max(0, room.getCapacity() - members.countByClassIdAndStatus(classId, ClassMember.ACTIVE));
        var verdict = eligibility.check(room, ids, now);
        Map<Long, String[]> people = verdict.people();
        Set<Long> enrolledAny = new HashSet<>(enrollments.enrolledUserIds(room.getCourseId(), ids));
        List<Map<String, Object>> rejected = new ArrayList<>();
        verdict.rejected().forEach((id, reason) -> rejected.add(rejected(id, enrolledAny.contains(id) ? people.get(id) : null, reason)));
        if (!rejected.isEmpty() || seatsLeft < ids.size()) {
            var error = ApiException.of(HttpStatus.CONFLICT, REJECTED)
                    .details(Map.of("seatsLeft", seatsLeft, "requested", ids.size(), "rejected", rejected));
            // client so error.code bulk_rejected nên giữ mã, chỉ đổi câu
            throw rejected.isEmpty() ? error.message("bulk_rejected_no_seats") : error;
        }
        List<MemberView> out = new ArrayList<>();
        for (Long id : ids) {
            var member = writes.save(members, new ClassMember(classId, room.getCourseId(), id, now, callerId),
                    "already_in_class");
            AfterCommit.run(() -> notifications.classAssigned(id, classId, member.getId()));
            // Một dòng nhật ký mỗi học viên, cùng dạng với xếp lẻ để lịch sử và tra cứu theo người không đổi.
            audit.record("CLASS_MEMBER_ASSIGN", "CLASS", classId, null, Map.of("userId", id));
            String[] p = people.get(id);
            out.add(new MemberView(id, p[0], EmailMask.mask(p[1]), member.getStatus(), member.getJoinedAt(), member.getLeftAt()));
        }
        return new BulkAssigned(classId, out.size(), out);
    }

    private Map<String, Object> rejected(Long id, String[] person, PlacementEligibility.Reason reason) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("userId", id);
        m.put("name", person == null ? null : person[0]);
        m.put("reason", reason.code);
        m.put("message", errorMessages.text(reason.message));
        return m;
    }
}
