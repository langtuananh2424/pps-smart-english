package com.pps.smartenglish.retention.service;

import com.pps.smartenglish.retention.api.UnreadCounter;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.profile.domain.UserProfile;
import com.pps.smartenglish.retention.domain.Notification;
import com.pps.smartenglish.retention.domain.NotificationGroup;
import com.pps.smartenglish.retention.dto.NotificationView;
import com.pps.smartenglish.retention.repository.NotificationRepository;
import com.pps.smartenglish.retention.service.PushDispatcher.Delivery;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.web.CursorPage;
import com.pps.smartenglish.shared.web.Cursors;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.LongFunction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR-RET-03: thông báo trong ứng dụng (nguồn sự thật) và giao thêm qua push. */
@Service
public class NotificationService implements UnreadCounter {

    public static final int DEFAULT_LIMIT = 20;
    public static final int MAX_LIMIT = 100;
    static final Duration WRITING_TTL = Duration.ofDays(1);
    private static final int PUSH_BATCH_SIZE = 500;
    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notifications;
    private final NotificationWriter writer;
    private final PushDispatcher push;
    private final ObjectMapper mapper;
    private final Clock clock;

    NotificationService(NotificationRepository notifications, NotificationWriter writer, PushDispatcher push, ObjectMapper mapper,
                        Clock clock) {
        this.notifications = notifications;
        this.writer = writer;
        this.push = push;
        this.mapper = mapper;
        this.clock = clock;
    }

    /**
     * Tạo thông báo đúng một lần theo (user, dedupeKey) rồi push. Chỉ bên chèn được dòng mới gửi push nên nhiều instance
     * hay nhiều vòng job không gửi hai lần. Trả id nếu vừa tạo.
     */
    public Optional<Long> notifyOnce(long userId, Notification.Type type, String title, String body, String url, String dedupeKey,
                                     Duration pushTtl) {
        var delivery = recordOnce(userId, type, payload(title, body, url), dedupeKey);
        delivery.ifPresent(d -> push.dispatch(NotificationGroup.of(type), List.of(d), pushTtl));
        return delivery.map(Delivery::notificationId);
    }

    private JsonNode payload(String title, String body, String url) {
        return mapper.createObjectNode().put("title", title).put("body", body).put("url", url);
    }

    private Optional<Delivery> recordOnce(long userId, Notification.Type type, JsonNode payload, String dedupeKey) {
        try {
            return writer.insertIfAbsent(userId, type, payload, dedupeKey).map(id -> new Delivery(userId, id, payload));
        } catch (DataIntegrityViolationException e) {
            return Optional.empty(); // request đồng thời đã tạo trước
        }
    }

    private <T> int notifyBatch(Collection<T> recipients, Notification.Type type, Duration ttl,
                                Function<T, Optional<Delivery>> record) {
        var group = NotificationGroup.of(type);
        var batch = new ArrayList<Delivery>();
        int created = 0;
        try {
            for (T recipient : recipients) {
                record.apply(recipient).ifPresent(batch::add);
                if (batch.size() == PUSH_BATCH_SIZE) {
                    var ready = batch;
                    batch = new ArrayList<>();
                    created += ready.size();
                    push.dispatch(group, ready, ttl);
                }
            }
        } finally {
            push.dispatch(group, batch, ttl);
        }
        return created + batch.size();
    }

    private void notifyMany(Collection<Long> userIds, Notification.Type type, JsonNode payload, LongFunction<String> dedupeKey) {
        notifyBatch(userIds, type, WRITING_TTL, id -> recordOnce(id, type, payload, dedupeKey.apply(id)));
    }

    int streakReminders(List<UserProfile> profiles, LocalDate day, Duration ttl) {
        var type = Notification.Type.STREAK_REMINDER;
        return notifyBatch(profiles, type, ttl, profile -> {
            var payload = payload("Giữ chuỗi " + profile.getStreakCurrent() + " ngày nhé!",
                    "Học một bài hôm nay để không mất chuỗi.", "/");
            try {
                return recordOnce(profile.getUserId(), type, payload, "STREAK:" + day);
            } catch (RuntimeException e) {
                log.warn("Nhắc streak lỗi cho một người dùng: {}", e.getClass().getSimpleName());
                return Optional.empty();
            }
        });
    }

    /** Bài viết chấm xong (dedupe theo job). Nội dung bài viết không bao giờ nằm trong thông báo. */
    public void writingGraded(long userId, long jobId) {
        // đường dẫn web tính một chỗ này; push và danh sách dùng chung payload.url (D-92)
        String url = notifications.findWritingQuestionId(jobId).map(q -> "/viet/" + q).orElse("/bai-tap");
        notifyOnce(userId, Notification.Type.WRITING_GRADED, "Bài viết đã chấm xong", "Mở để xem điểm và nhận xét.",
                url, "WRITING_GRADED:" + jobId, WRITING_TTL);
    }

    /**
     * D-149: lượt đã nộp và job chấm cuối xong thì một thông báo cho lượt. Chưa xong (còn job chờ, hoặc lượt chưa nộp) thì
     * không làm gì; hai job cuối xong cùng lúc cùng gọi vào đây, dedupe theo lượt giữ lại đúng một.
     */
    public void exerciseGraded(long userId, long attemptId) {
        notifications.findSettledAttempt(attemptId, userId).ifPresent(a -> notifyOnce(userId, Notification.Type.EXERCISE_GRADED,
                "Bài \"" + a.getTitle() + "\" đã chấm xong", "Mở để xem kết quả.",
                Boolean.TRUE.equals(a.getExtra()) ? "/bai-tap/luyen-them/" + attemptId : "/bai-tap/" + a.getBankId() + "/ket-qua/" + attemptId, "EXERCISE_GRADED:" + attemptId, WRITING_TTL));
    }

    /** Nhân viên trả lời ticket (FR-SUP-02), dedupe theo tin nhắn. Nội dung tin nhắn không nằm trong thông báo. */
    public void ticketReply(long userId, long ticketId, long messageId) {
        notifyOnce(userId, Notification.Type.TICKET_REPLY, "Nhân viên đã trả lời", "Mở hỗ trợ để xem tin nhắn.",
                "/ho-tro/" + ticketId, "TICKET_REPLY:" + messageId, WRITING_TTL);
    }

    /** Giáo vụ xếp học viên vào lớp (FR-CLS-03), dedupe theo bản ghi thành viên. */
    public void classAssigned(long userId, long classId, long memberId) {
        notifyOnce(userId, Notification.Type.CLASS_ASSIGNED, "Bạn đã được xếp lớp", "Mở để xem thông tin lớp học.",
                "/lop-cua-toi", "CLASS_ASSIGNED:" + memberId, WRITING_TTL);
    }

    /** Giáo vụ chuyển học viên sang lớp khác (FR-CLS-03). */
    public void classTransferred(long userId, long classId, long memberId) {
        notifyOnce(userId, Notification.Type.CLASS_TRANSFERRED, "Bạn đã được chuyển lớp", "Mở để xem lớp mới.",
                "/lop-cua-toi", "CLASS_TRANSFERRED:" + memberId, WRITING_TTL);
    }

    /** Buổi học đổi giờ/link hoặc bị hủy (FR-SES-03). Mỗi lần đổi là một thông báo riêng (khóa theo thời điểm). */
    public void sessionChanged(Collection<Long> userIds, long sessionId, boolean cancelled) {
        String key = "SESSION_CHANGED:" + sessionId + ":" + Instant.now(clock).toEpochMilli();
        notifyMany(userIds, Notification.Type.SESSION_CHANGED,
                payload(cancelled ? "Buổi học đã hủy" : "Buổi học đã đổi lịch", "Mở để xem lịch học mới.", "/lop-cua-toi/lich"),
                id -> key);
    }

    /** Nhắc buổi học sắp diễn ra (FR-SES-03), một lần cho mỗi buổi và mỗi lần đổi giờ. */
    public void sessionReminder(Collection<Long> userIds, long sessionId, long startsAtMillis) {
        notifyMany(userIds, Notification.Type.SESSION_REMINDER,
                payload("Sắp đến giờ học", "Mở để xem giờ và link buổi học.", "/lop-cua-toi/lich"),
                id -> "SESSION_REMINDER:" + sessionId + ":" + startsAtMillis);
    }

    /** Nhắc người dạy trước buổi (FR-SES-03, D-181); cùng khóa chống trùng với học viên, khóa theo từng người nhận. */
    public void sessionReminderStaff(Collection<Long> userIds, long classId, long sessionId, long startsAtMillis, String body) {
        var day = Instant.ofEpochMilli(startsAtMillis).atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toLocalDate();
        notifyMany(userIds, Notification.Type.SESSION_REMINDER,
                payload("Sắp đến giờ dạy", body, "/giang-day/lich?lop=" + classId + "&ngay=" + day),
                id -> "SESSION_REMINDER:" + sessionId + ":" + startsAtMillis);
    }

    /** Giáo viên giao bài mới (FR-ASG-01), dedupe theo bài và người nhận. */
    public void assignmentNew(Collection<Long> userIds, long classId, long assignmentId) {
        notifyMany(userIds, Notification.Type.ASSIGNMENT_NEW, payload("Bạn có bài tập mới", "Mở để xem bài và hạn nộp.",
                "/lop/" + classId + "/bai-giao/" + assignmentId), id -> "ASSIGNMENT_NEW:" + assignmentId + ":" + id);
    }

    /** Nhắc hạn nộp bài được giao (FR-ASG-02). */
    public void assignmentDue(Collection<Long> userIds, long classId, long assignmentId) {
        notifyMany(userIds, Notification.Type.ASSIGNMENT_DUE, payload("Sắp đến hạn nộp bài", "Mở để làm và nộp bài được giao.",
                "/lop/" + classId + "/bai-giao/" + assignmentId), id -> "ASSIGNMENT_DUE:" + assignmentId + ":" + id);
    }

    /** Giáo viên sửa điểm hoặc nhận xét (FR-ASG-03); mỗi lần sửa một thông báo (khóa theo bản ghi sửa). */
    public void assignmentGraded(long userId, long classId, long assignmentId, long overrideId) {
        notifyOnce(userId, Notification.Type.ASSIGNMENT_GRADED, "Giáo viên đã chấm bài của bạn", "Mở để xem điểm và nhận xét.",
                "/lop/" + classId + "/bai-giao/" + assignmentId, "ASSIGNMENT_GRADED:" + overrideId, WRITING_TTL);
    }

    @Transactional(readOnly = true)
    public CursorPage<NotificationView> list(long userId, String limit, String cursor) {
        int size = Cursors.size(limit, DEFAULT_LIMIT, MAX_LIMIT);
        List<Notification> rows = notifications.findPage(userId, Cursors.decode(cursor), PageRequest.of(0, size + 1));
        boolean more = rows.size() > size;
        List<Notification> page = more ? rows.subList(0, size) : rows;
        return new CursorPage<>(page.stream().map(NotificationService::view).toList(),
                more ? Cursors.encode(page.get(size - 1).getId()) : null);
    }

    @Transactional(readOnly = true)
    @Override
    public long unreadCount(long userId) {
        return notifications.countByUserIdAndReadAtIsNull(userId);
    }

    /** Chỉ của chính mình, người khác 404; đọc lại giữ thời điểm đọc đầu tiên. */
    @Transactional
    public NotificationView markRead(long userId, long id) {
        notifications.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "notification_not_found", "Không tìm thấy thông báo"));
        notifications.markRead(id, userId, Instant.now(clock));
        return view(notifications.findByIdAndUserId(id, userId).orElseThrow());
    }

    /** Chỉ dòng của chính mình; trả số thông báo vừa đổi. */
    @Transactional
    public int markAllRead(long userId) {
        return notifications.markAllRead(userId, Instant.now(clock));
    }

    private static NotificationView view(Notification n) {
        return new NotificationView(n.getId(), n.getType().name(), n.getPayload(), n.getCreatedAt(), n.getReadAt());
    }
}
