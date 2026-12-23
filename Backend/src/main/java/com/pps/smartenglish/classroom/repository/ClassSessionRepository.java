package com.pps.smartenglish.classroom.repository;

import com.pps.smartenglish.classroom.domain.ClassSession;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClassSessionRepository extends JpaRepository<ClassSession, Long> {

    Optional<ClassSession> findByIdAndClassId(Long id, Long classId);

    /** Buổi bắt đầu trong [from, to). viewerId = 0: nhân sự thấy tất cả; học viên (id > 0) thấy buổi nhóm và buổi kèm của mình. */
    @Query("select s from ClassSession s where s.classId = :classId and s.startsAt >= :from and s.startsAt < :to "
            + "and (:viewerId = 0 or s.kind = 'GROUP' or s.studentId = :viewerId) order by s.startsAt, s.id")
    List<ClassSession> range(@Param("classId") Long classId, @Param("from") Instant from, @Param("to") Instant to,
                             @Param("viewerId") long viewerId);

    /** Buổi nhóm còn hiệu lực của nhiều lớp bắt đầu trong [from, to): nguồn lịch tuần khi chọn lớp (D-244). */
    @Query("select s from ClassSession s where s.classId in :classIds and s.kind = 'GROUP' and s.status = 'SCHEDULED' "
            + "and s.startsAt >= :from and s.startsAt < :to order by s.startsAt, s.id")
    List<ClassSession> upcomingGroup(@Param("classIds") Collection<Long> classIds, @Param("from") Instant from, @Param("to") Instant to);

    /** Như range nhưng cho nhiều lớp (lịch gộp). */
    @Query("select s from ClassSession s where s.classId in :classIds and s.startsAt >= :from and s.startsAt < :to "
            + "and (:viewerId = 0 or s.kind = 'GROUP' or s.studentId = :viewerId) order by s.startsAt, s.id")
    List<ClassSession> rangeIn(@Param("classIds") Collection<Long> classIds, @Param("from") Instant from, @Param("to") Instant to,
                               @Param("viewerId") long viewerId);

    /** Buổi SCHEDULED khác của người dạy giao [start, end) ở bất kỳ lớp nào; chạm ranh không tính. Dùng Pageable(0,1) lấy buổi sớm nhất. */
    @Query("select s from ClassSession s where s.status = 'SCHEDULED' and s.taughtBy = :teacherId and s.id <> :excludeId "
            + "and s.startsAt < :end and s.endsAt > :start order by s.startsAt, s.id")
    List<ClassSession> overlapsOfTeacher(@Param("teacherId") Long teacherId, @Param("start") Instant start, @Param("end") Instant end,
                                         @Param("excludeId") long excludeId, Pageable page);

    /** Buổi SCHEDULED khác giao [start, end) của học viên: buổi nhóm của lớp đang học hoặc buổi kèm 1-1 của chính họ. */
    @Query("select s from ClassSession s where s.status = 'SCHEDULED' and s.id <> :excludeId and s.startsAt < :end and s.endsAt > :start "
            + "and ((s.kind = 'TUTORING' and s.studentId = :studentId) or (s.kind = 'GROUP' and s.classId in "
            + "(select m.classId from ClassMember m where m.userId = :studentId and m.status = 'ACTIVE'))) order by s.startsAt, s.id")
    List<ClassSession> overlapsOfStudent(@Param("studentId") Long studentId, @Param("start") Instant start, @Param("end") Instant end,
                                         @Param("excludeId") long excludeId, Pageable page);

    /** Buổi kèm 1-1 SCHEDULED giao [start, end) của một học viên ACTIVE trong lớp (kiểm khi xếp buổi nhóm). */
    @Query("select s from ClassSession s where s.status = 'SCHEDULED' and s.kind = 'TUTORING' and s.id <> :excludeId "
            + "and s.startsAt < :end and s.endsAt > :start and s.studentId in "
            + "(select m.userId from ClassMember m where m.classId = :classId and m.status = 'ACTIVE') order by s.startsAt, s.id")
    List<ClassSession> overlapsTutoringOfClass(@Param("classId") Long classId, @Param("start") Instant start, @Param("end") Instant end,
                                               @Param("excludeId") long excludeId, Pageable page);

    /** Buổi còn hiệu lực, chưa nhắc, bắt đầu trong (now, until]. */
    @Query("select s from ClassSession s where s.status = 'SCHEDULED' and s.remindedAt is null "
            + "and s.startsAt > :now and s.startsAt <= :until order by s.startsAt")
    List<ClassSession> dueForReminder(@Param("now") Instant now, @Param("until") Instant until);

    /** Nhận việc nhắc: chỉ một instance thắng (UPDATE có điều kiện). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update ClassSession s set s.remindedAt = :now where s.id = :id and s.remindedAt is null and s.status = 'SCHEDULED'")
    int claimReminder(@Param("id") Long id, @Param("now") Instant now);
}
