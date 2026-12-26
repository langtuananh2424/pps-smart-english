package com.pps.smartenglish.support.service;

import com.pps.smartenglish.retention.service.NotificationService;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.config.AfterCommit;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.web.CursorPage;
import com.pps.smartenglish.shared.web.Cursors;
import com.pps.smartenglish.shared.web.EmailMask;
import com.pps.smartenglish.shared.web.LikePattern;
import com.pps.smartenglish.shared.web.ListPage;
import com.pps.smartenglish.support.dto.TicketDtos.AssigneeOption;
import com.pps.smartenglish.support.dto.TicketDtos.MessageView;
import com.pps.smartenglish.support.dto.TicketDtos.StaffTicketDetail;
import com.pps.smartenglish.support.dto.TicketDtos.StaffTicketRow;
import com.pps.smartenglish.support.domain.SupportTicket;
import com.pps.smartenglish.support.repository.SupportTicketRepository;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * FR-SUP-02, phía nhân viên (quyền ticket.manage): xem hộp thư, nhận xử lý, trả lời, đóng. Một ticket chỉ một người xử lý
 * tại một thời điểm (BQ-09, trả lời tạm); nhận và trả lời đều là UPDATE có điều kiện nên không có hai người cùng giành.
 */
@Service
public class TicketStaffService {

    private static final Pattern TICKET_ID = Pattern.compile("#?([0-9]{1,18})");
    public static final int DEFAULT_LIMIT = 20;
    public static final int MAX_LIMIT = 100;
    /** Số ticket gần nhất hiện trên hồ sơ học viên. */
    public static final int PROFILE_LIMIT = 20;

    private final SupportTicketRepository tickets;
    private final TicketMessenger messenger;
    private final NotificationService notifications;
    private final AuditRecorder audit;
    private final Clock clock;

    TicketStaffService(SupportTicketRepository tickets, TicketMessenger messenger, NotificationService notifications,
                       AuditRecorder audit, Clock clock) {
        this.tickets = tickets;
        this.messenger = messenger;
        this.notifications = notifications;
        this.audit = audit;
        this.clock = clock;
    }

    /**
     * status rỗng/null = mọi trạng thái; assignee rỗng = mọi người, "me" = của tôi, "none" = chưa ai nhận, số = mã nhân viên;
     * sai giá trị thì 400. q tìm theo mã ticket (12 hoặc #12), tiêu đề, tên hoặc email học viên.
     */
    @Transactional(readOnly = true)
    public CursorPage<StaffTicketRow> list(long staffId, String status, String assignee, String q, String page, String limit, String cursor) {
        var at = ListPage.of(page, limit, cursor, DEFAULT_LIMIT, MAX_LIMIT);
        String st = status == null ? "" : status.strip().toUpperCase();
        if (!st.isEmpty() && !List.of(SupportTicket.OPEN, SupportTicket.IN_PROGRESS, SupportTicket.CLOSED).contains(st)) {
            throw ApiException.invalid("status", "ticket_status_invalid");
        }
        long who = switch (assignee == null ? "" : assignee.strip().toLowerCase()) {
            case "" -> 0L;
            case "me" -> staffId;
            case "none" -> -1L;
            default -> staffIdOf(assignee);
        };
        String key = LikePattern.contains(q);
        long ticketId = ticketIdIn(q);
        var rows = tickets.staffPage(st, who, key, ticketId, Cursors.decode(at.cursor()), at.fetch(), at.offset()).stream()
                .map(TicketStaffService::row).map(TicketStaffService::masked).toList();
        return at.result(rows, t -> Cursors.encode(t.id()), () -> tickets.countInbox(st, who, key, ticketId), Function.identity());
    }

    /** Mã ticket trong ô tìm, 0 nếu không phải số. */
    private static long ticketIdIn(String q) {
        var m = TICKET_ID.matcher(q == null ? "" : q.strip());
        return m.matches() ? Long.parseLong(m.group(1)) : 0;
    }

    /** Lọc theo mã người nhận: chỉ nhận số dương, mã không ai dùng thì chỉ ra danh sách rỗng. */
    private static long staffIdOf(String raw) {
        try {
            long id = Long.parseLong(raw.strip());
            if (id > 0) {
                return id;
            }
        } catch (NumberFormatException ignored) {
            // rơi xuống báo lỗi bên dưới
        }
        throw ApiException.invalid("assignee", "assignee_invalid");
    }

    /** Người nhận để chọn ở bộ lọc hộp thư. */
    @Transactional(readOnly = true)
    public List<AssigneeOption> assignees() {
        return tickets.assignees().stream().map(r -> new AssigneeOption(((Number) r[0]).longValue(), (String) r[1])).toList();
    }

    /** Khối ticket trên hồ sơ học viên (#22): tối đa PROFILE_LIMIT ticket mới nhất. Học viên không tồn tại thì danh sách rỗng. */
    @Transactional(readOnly = true)
    public List<StaffTicketRow> forStudent(long studentId) {
        return tickets.studentRows(studentId, PROFILE_LIMIT).stream().map(TicketStaffService::row).map(TicketStaffService::masked).toList();
    }

    @Transactional(readOnly = true)
    public StaffTicketDetail get(long id, Long after) {
        return new StaffTicketDetail(row(id), messenger.after(id, after));
    }

    /** Nhận xử lý (idempotent với chính người đã nhận). 409 ticket_taken nếu người khác đã nhận, ticket_closed nếu đã đóng. */
    @Transactional
    public StaffTicketRow claim(long staffId, long id) {
        var before = row(id);
        claimOrFail(staffId, before);
        audit.record("TICKET_CLAIM", "SUPPORT_TICKET", id, Map.of("status", before.status()), Map.of("status", SupportTicket.IN_PROGRESS));
        return row(id);
    }

    /** Trả lời; ticket còn mở thì tự nhận. Học viên nhận thông báo đẩy (nội dung không nằm trong thông báo). */
    @Transactional
    public MessageView reply(long staffId, long id, String body) {
        claimOrFail(staffId, row(id));
        var m = messenger.add(id, staffId, true, body);
        long studentId = row(id).studentId();
        long messageId = m.getId();
        AfterCommit.run(() -> notifications.ticketReply(studentId, id, messageId)); // ghi bằng transaction riêng
        return new MessageView(m.getId(), true, m.getBody(), m.getCreatedAt());
    }

    /** Idempotent. Nhân viên có quyền đóng ticket bất kỳ (ví dụ người nhận nghỉ giữa chừng). */
    @Transactional
    public StaffTicketRow close(long id) {
        var before = row(id);
        if (tickets.close(id, clock.instant()) > 0) {
            audit.record("TICKET_CLOSE", "SUPPORT_TICKET", id, Map.of("status", before.status()), Map.of("status", SupportTicket.CLOSED));
        }
        return row(id);
    }

    private void claimOrFail(long staffId, StaffTicketRow current) {
        if (tickets.claim(current.id(), staffId, clock.instant()) > 0) {
            return;
        }
        if (SupportTicket.CLOSED.equals(current.status())) {
            throw ApiException.of(HttpStatus.CONFLICT, "ticket_closed");
        }
        throw ApiException.of(HttpStatus.CONFLICT, "ticket_taken");
    }

    private StaffTicketRow row(long id) {
        return tickets.staffRow(id).stream().findFirst().map(TicketStaffService::row)
                .orElseThrow(() -> ApiException.of(HttpStatus.NOT_FOUND, "ticket_not_found"));
    }

    private static StaffTicketRow masked(StaffTicketRow t) {
        return new StaffTicketRow(t.id(), t.subject(), t.status(), t.studentId(), EmailMask.mask(t.studentEmail()), t.studentName(),
                t.assignedTo(), t.assigneeName(), t.lastMessageAt(), t.createdAt());
    }

    private static StaffTicketRow row(Object[] r) {
        return new StaffTicketRow(((Number) r[0]).longValue(), (String) r[1], (String) r[2], ((Number) r[3]).longValue(), (String) r[4],
                (String) r[5], r[6] == null ? null : ((Number) r[6]).longValue(), (String) r[9], instant(r[7]), instant(r[8]));
    }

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
