package com.pps.smartenglish.classroom.service;

import com.pps.smartenglish.classroom.domain.ClassMember;
import com.pps.smartenglish.classroom.domain.ClassRoom;
import com.pps.smartenglish.classroom.repository.ClassMemberRepository;
import com.pps.smartenglish.classroom.repository.ClassRepository;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * D-206 (FR-CLS-08): xếp lớp hàng loạt cho học viên giáo vụ vừa cấp. Nguồn gọi kiểm trước mọi điều kiện (lớp mở, đủ chỗ,
 * chưa ở lớp khác) rồi mới ghi, vì lỗi ném giữa chừng làm hỏng cả transaction.
 */
@Service
public class ClassPlacements {

    /** Ảnh chụp một lớp: active là số học viên đang học. */
    public record Target(long id, long courseId, String name, boolean open, int capacity, long active) {

        public long freeSeats() {
            return Math.max(0, capacity - active);
        }
    }

    private final ClassService classes;
    private final ClassRepository classRepo;
    private final ClassMemberRepository members;
    private final ClassMemberService memberService;

    ClassPlacements(ClassService classes, ClassRepository classRepo, ClassMemberRepository members, ClassMemberService memberService) {
        this.classes = classes;
        this.classRepo = classRepo;
        this.members = members;
        this.memberService = memberService;
    }

    public Optional<Target> find(long classId) {
        return classRepo.findById(classId).map(this::target);
    }

    /** Khóa dòng lớp tới hết transaction để sĩ số đếm được không đổi trong lúc ghi cả lô. */
    public Target lock(long classId) {
        return target(classes.lock(classId));
    }

    /** userId → id lớp đang học của khóa. */
    public Map<Long, Long> activeClassOf(Collection<Long> userIds, long courseId) {
        Map<Long, Long> out = new HashMap<>();
        if (!userIds.isEmpty()) {
            members.findByCourseIdAndStatusAndUserIdIn(courseId, ClassMember.ACTIVE, userIds)
                    .forEach(m -> out.put(m.getUserId(), m.getClassId()));
        }
        return out;
    }

    /** Xếp như FR-CLS-03: lịch sử, thông báo sau commit, nhật ký CLASS_MEMBER_ASSIGN. */
    public void place(long callerId, long classId, long userId) {
        memberService.assign(callerId, classId, userId);
    }

    private Target target(ClassRoom r) {
        return new Target(r.getId(), r.getCourseId(), r.getName(), r.isOpen(), r.getCapacity(),
                members.countByClassIdAndStatus(r.getId(), ClassMember.ACTIVE));
    }
}
