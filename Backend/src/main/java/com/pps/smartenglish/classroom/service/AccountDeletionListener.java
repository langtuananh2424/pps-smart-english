package com.pps.smartenglish.classroom.service;

import com.pps.smartenglish.classroom.domain.ClassMember;
import com.pps.smartenglish.classroom.repository.ClassMemberRepository;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.event.AccountDeleted;
import com.pps.smartenglish.shared.event.AccountDeleting;
import java.util.List;
import java.util.Map;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Học viên tự xóa tài khoản: rút khỏi các lớp đang học (WITHDRAWN, người rút là chính học viên) để giáo viên, giáo vụ không còn
 * thấy học viên này trong sĩ số đang học và chỗ trong lớp được nhả. Lịch sử lớp, điểm danh, bài nộp giữ nguyên.
 * Chạy trong transaction xóa tài khoản.
 */
@Component
class AccountDeletionListener {

    static final String REASON = "Học viên tự xóa tài khoản";

    private final ClassService classes;
    private final ClassMemberRepository members;
    private final AuditRecorder audit;

    AccountDeletionListener(ClassService classes, ClassMemberRepository members, AuditRecorder audit) {
        this.classes = classes;
        this.members = members;
        this.audit = audit;
    }

    /** Khóa lớp trước khi bên xóa khóa dòng user, theo id tăng dần như các thao tác xếp lớp khác, để không deadlock. */
    @EventListener
    public void onAccountDeleting(AccountDeleting e) {
        activeClassIds(e.userId()).forEach(classes::lock);
    }

    @EventListener
    public void onAccountDeleted(AccountDeleted e) {
        for (long classId : activeClassIds(e.userId())) {
            classes.lock(classId);
            members.findByClassIdAndUserIdAndStatus(classId, e.userId(), ClassMember.ACTIVE).ifPresent(m -> {
                m.leave(ClassMember.WITHDRAWN, classes.now(), e.userId());
                members.saveAndFlush(m);
                audit.record("CLASS_MEMBER_WITHDRAW", "CLASS", classId, Map.of("userId", e.userId()), null, REASON);
            });
        }
    }

    private List<Long> activeClassIds(long userId) {
        return members.findByUserIdAndStatus(userId, ClassMember.ACTIVE).stream().map(ClassMember::getClassId).distinct().sorted().toList();
    }
}
