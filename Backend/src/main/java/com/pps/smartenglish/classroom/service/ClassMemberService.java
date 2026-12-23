package com.pps.smartenglish.classroom.service;

import com.pps.smartenglish.classroom.domain.ClassMember;
import com.pps.smartenglish.classroom.domain.ClassRoom;
import com.pps.smartenglish.classroom.dto.ClassDtos.HistoryRow;
import com.pps.smartenglish.classroom.dto.ClassDtos.MemberView;
import com.pps.smartenglish.classroom.dto.ClassDtos.MyWaiting;
import com.pps.smartenglish.classroom.dto.ClassDtos.WaitingRow;
import com.pps.smartenglish.classroom.repository.ClassMemberRepository;
import com.pps.smartenglish.classroom.repository.ClassRepository;
import com.pps.smartenglish.classroom.repository.ClassSettingsRepository;
import com.pps.smartenglish.commerce.repository.EnrollmentRepository;
import com.pps.smartenglish.retention.service.NotificationService;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.persistence.CmsWrites;
import com.pps.smartenglish.shared.web.CursorPage;
import com.pps.smartenglish.shared.web.EmailMask;
import com.pps.smartenglish.shared.web.LikePattern;
import com.pps.smartenglish.shared.web.ListPage;
import java.sql.Timestamp;
import java.time.Instant;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * FR-CLS-02, FR-CLS-03: danh sách chờ xếp lớp, xếp, chuyển, rút học viên. Mọi thao tác khóa dòng lớp (chuyển khóa cả hai lớp theo
 * thứ tự id để không deadlock) nên sĩ số không bị vượt khi nhiều giáo vụ xếp cùng lúc; unique live_key chốt thêm ở DB một lớp
 * đang học mỗi khóa. Rời lớp thì giữ dòng cũ với trạng thái mới (lịch sử).
 */
@Service
public class ClassMemberService {

    private final ClassService classes;
    private final ClassRepository classRepo;
    private final ClassMemberRepository members;
    private final PlacementEligibility eligibility;
    private final ClassSettingsRepository settings;
    private final EnrollmentRepository enrollments;
    private final NotificationService notifications;
    private final CmsWrites writes;
    private final AuditRecorder audit;

    ClassMemberService(ClassService classes, ClassRepository classRepo, ClassMemberRepository members, PlacementEligibility eligibility, ClassSettingsRepository settings,
                       EnrollmentRepository enrollments, NotificationService notifications, CmsWrites writes, AuditRecorder audit) {
        this.classes = classes;
        this.classRepo = classRepo;
        this.members = members;
        this.eligibility = eligibility;
        this.settings = settings;
        this.enrollments = enrollments;
        this.notifications = notifications;
        this.writes = writes;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public CursorPage<WaitingRow> waiting(Long courseId, String q, String page, String limit, String cursor) {
        var at = ListPage.of(page, limit, cursor, ClassService.DEFAULT_LIMIT, ClassService.MAX_LIMIT);
        Object[] after = decodeWaiting(at.cursor());
        long course = courseId == null ? 0 : courseId;
        String like = LikePattern.contains(q);
        Instant now = classes.now();
        int block = settings.findById(1).orElseThrow().isAllowReassignCompleted() ? 0 : 1;
        var rows = members.waiting(course, like, now, block, (Instant) after[0], (Long) after[1], at.fetch(), at.offset());
        return at.result(rows, r -> encodeWaiting(waitingRow(r)), () -> members.countWaiting(course, like, now, block),
                kept -> kept.stream().map(ClassMemberService::waitingRow).toList());
    }

    /** Khóa con trỏ: (ngày mua theo micro giây, id đăng ký) vì danh sách chờ sắp theo ngày mua tăng dần. */
    private static String encodeWaiting(WaitingRow r) {
        long micros = ChronoUnit.MICROS.between(Instant.EPOCH, r.purchasedAt());
        return Base64.getUrlEncoder().withoutPadding().encodeToString((micros + ":" + r.enrollmentId()).getBytes(StandardCharsets.UTF_8));
    }

    private static Object[] decodeWaiting(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return new Object[] {Instant.EPOCH.minus(1, ChronoUnit.DAYS), -1L};
        }
        try {
            String[] p = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8).split(":");
            return new Object[] {Instant.EPOCH.plus(Long.parseLong(p[0]), ChronoUnit.MICROS), Long.parseLong(p[1])};
        } catch (RuntimeException e) {
            throw ApiException.validation("cursor", "Con trỏ không hợp lệ");
        }
    }

    /** Khóa có lớp học viên đã mua còn hạn mà chưa có lớp, mua sớm nhất trước (B4). */
    @Transactional(readOnly = true)
    public List<MyWaiting> waitingOf(long userId) {
        return members.waitingOf(userId, classes.now()).stream()
                .map(r -> new MyWaiting(((Number) r[0]).longValue(), (String) r[1], instant(r[2]))).toList();
    }

    @Transactional
    public MemberView assign(long callerId, long classId, long userId) {
        ClassRoom room = classes.lock(classId);
        ClassService.requireOpen(room);
        requirePlaceable(room, userId);
        requireRoom(room);
        var member = writes.save(members, new ClassMember(classId, room.getCourseId(), userId, classes.now(), callerId),
                "already_in_class", "Học viên đã có lớp đang học trong khóa này");
        AfterCommit.run(() -> notifications.classAssigned(userId, classId, member.getId()));
        audit.record("CLASS_MEMBER_ASSIGN", "CLASS", classId, null, Map.of("userId", userId));
        return view(member);
    }

    /** Chuyển sang lớp khác cùng khóa: dòng cũ thành TRANSFERRED (flush trước để nhả live_key), tạo dòng mới ACTIVE. */
    @Transactional
    public MemberView transfer(long callerId, long fromClassId, long userId, long toClassId) {
        if (fromClassId == toClassId) {
            throw ApiException.validation("toClassId", "Lớp đích phải khác lớp hiện tại");
        }
        ClassRoom first = classes.lock(Math.min(fromClassId, toClassId));
        ClassRoom second = classes.lock(Math.max(fromClassId, toClassId));
        ClassRoom from = first.getId() == fromClassId ? first : second;
        ClassRoom to = first.getId() == toClassId ? first : second;
        ClassMember old = members.findByClassIdAndUserIdAndStatus(fromClassId, userId, ClassMember.ACTIVE)
                .orElseThrow(ClassMemberService::notMember);
        if (!from.getCourseId().equals(to.getCourseId())) {
            throw new ApiException(HttpStatus.CONFLICT, "course_mismatch", "Chỉ chuyển giữa các lớp cùng một khóa");
        }
        ClassService.requireOpen(to);
        requireEligible(userId, to.getCourseId());
        requireRoom(to);
        old.leave(ClassMember.TRANSFERRED, classes.now(), callerId);
        members.saveAndFlush(old);
        var member = writes.save(members, new ClassMember(toClassId, to.getCourseId(), userId, classes.now(), callerId),
                "already_in_class", "Học viên đã có lớp đang học trong khóa này");
        AfterCommit.run(() -> notifications.classTransferred(userId, toClassId, member.getId()));
        audit.record("CLASS_MEMBER_TRANSFER", "CLASS", fromClassId, Map.of("classId", fromClassId), Map.of("classId", toClassId, "userId", userId));
        return view(member);
    }

    @Transactional
    public MemberView withdraw(long callerId, long classId, long userId) {
        classes.lock(classId);
        ClassMember member = members.findByClassIdAndUserIdAndStatus(classId, userId, ClassMember.ACTIVE)
                .orElseThrow(ClassMemberService::notMember);
        member.leave(ClassMember.WITHDRAWN, classes.now(), callerId);
        members.saveAndFlush(member);
        audit.record("CLASS_MEMBER_WITHDRAW", "CLASS", classId, Map.of("userId", userId), null);
        return view(member);
    }

    /** Roster của một lớp, mọi trạng thái, theo thứ tự vào lớp. */
    @Transactional(readOnly = true)
    public List<MemberView> roster(long classId) {
        var rows = members.findByClassIdOrderByIdAsc(classId);
        var people = people(rows.stream().map(ClassMember::getUserId).distinct().toList());
        return rows.stream().map(m -> memberView(m, people.get(m.getUserId()))).toList();
    }

    /** Lịch sử lớp của một học viên (FR-CLS-03: giữ lịch sử xếp, chuyển). */
    @Transactional(readOnly = true)
    public List<HistoryRow> history(long userId) {
        var rows = members.findByUserIdOrderByIdDesc(userId);
        Map<Long, String> names = new HashMap<>();
        classRepo.findAllById(rows.stream().map(ClassMember::getClassId).distinct().toList()).forEach(c -> names.put(c.getId(), c.getName()));
        var actors = people(rows.stream().flatMap(m -> java.util.stream.Stream.of(m.getJoinedBy(), m.getLeftBy()))
                .filter(java.util.Objects::nonNull).distinct().toList());
        return rows.stream().map(m -> new HistoryRow(m.getClassId(), names.get(m.getClassId()), m.getStatus(), m.getJoinedAt(), m.getLeftAt(),
                actorName(actors, m.getJoinedBy()), actorName(actors, m.getLeftBy()))).toList();
    }

    private static String actorName(Map<Long, String[]> people, Long id) {
        String[] p = id == null ? null : people.get(id);
        return p == null ? null : p[0];
    }

    /** Xếp lẻ dùng chung luật với xếp hàng loạt (PlacementEligibility); giữ mã lỗi cũ của xếp lẻ. */
    private void requirePlaceable(ClassRoom room, long userId) {
        var reason = eligibility.check(room, List.of(userId), classes.now()).rejected().get(userId);
        if (reason == null) {
            return;
        }
        throw switch (reason) {
            case NOT_STUDENT -> new ApiException(HttpStatus.NOT_FOUND, "student_not_found", "Không tìm thấy học viên");
            case NOT_ELIGIBLE -> new ApiException(HttpStatus.CONFLICT, "not_enrolled", "Học viên chưa mua khóa này hoặc khóa đã hết hạn");
            case ALREADY_IN_CLASS -> new ApiException(HttpStatus.CONFLICT, "already_in_class", "Học viên đã có lớp đang học trong khóa này");
            case NOT_WAITING -> new ApiException(HttpStatus.CONFLICT, "not_waiting", reason.message);
        };
    }

    /** Đã mua khóa của lớp và còn hạn; không thì 409 not_enrolled. */
    private void requireEligible(long userId, long courseId) {
        boolean ok = enrollments.findByUserIdAndCourseId(userId, courseId).map(e -> e.isActiveAt(classes.now())).orElse(false);
        if (!ok) {
            throw new ApiException(HttpStatus.CONFLICT, "not_enrolled", "Học viên chưa mua khóa này hoặc khóa đã hết hạn");
        }
    }

    private void requireRoom(ClassRoom room) {
        if (members.countByClassIdAndStatus(room.getId(), ClassMember.ACTIVE) >= room.getCapacity()) {
            throw new ApiException(HttpStatus.CONFLICT, "class_full", "Lớp đã đủ sĩ số");
        }
    }

    private MemberView view(ClassMember m) {
        return memberView(m, people(List.of(m.getUserId())).get(m.getUserId()));
    }

    private static MemberView memberView(ClassMember m, String[] person) {
        return new MemberView(m.getUserId(), person == null ? null : person[0], person == null ? null : EmailMask.mask(person[1]), m.getStatus(),
                m.getJoinedAt(), m.getLeftAt());
    }

    /** userId → [tên hiển thị, email]. */
    private Map<Long, String[]> people(List<Long> ids) {
        Map<Long, String[]> map = new HashMap<>();
        classRepo.people(ids).forEach(r -> map.put(((Number) r[0]).longValue(), new String[] {(String) r[1], (String) r[2]}));
        return map;
    }

    private static ApiException notMember() {
        return new ApiException(HttpStatus.NOT_FOUND, "member_not_found", "Học viên không đang học lớp này");
    }

    private static WaitingRow waitingRow(Object[] r) {
        return new WaitingRow(((Number) r[0]).longValue(), ((Number) r[1]).longValue(), (String) r[2], EmailMask.mask((String) r[3]),
                ((Number) r[4]).longValue(), (String) r[5], instant(r[6]), (String) r[7]);
    }

    /** H2 trả Timestamp hoặc OffsetDateTime tùy cột, PostgreSQL trả Timestamp/OffsetDateTime: chấp nhận cả ba. */
    private static Instant instant(Object o) {
        if (o instanceof Instant i) {
            return i;
        }
        if (o instanceof OffsetDateTime odt) {
            return odt.toInstant();
        }
        return ((Timestamp) o).toInstant();
    }
}
