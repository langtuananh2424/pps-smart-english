package com.pps.smartenglish.auth.service;

import com.pps.smartenglish.auth.domain.User;
import com.pps.smartenglish.auth.dto.AccountAdminDtos.AccountView;
import com.pps.smartenglish.auth.repository.AccessRepository;
import com.pps.smartenglish.auth.repository.UserRepository;
import com.pps.smartenglish.profile.service.ProfileService;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.security.CurrentUser;
import com.pps.smartenglish.shared.web.CursorPage;
import com.pps.smartenglish.shared.web.Cursors;
import com.pps.smartenglish.shared.web.EmailMask;
import com.pps.smartenglish.shared.web.LikePattern;
import com.pps.smartenglish.shared.web.ListPage;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Quản lý tài khoản (FR-ADM-07, D-184): danh sách, khóa (có lý do), mở khóa. Tài khoản học viên đã tự xóa hiện với
 * trạng thái DELETED, email và tên đăng nhập gốc, chỉ xem. Chỉ chặn đăng nhập và thu hồi phiên;
 * quyền học và hạn khóa học giữ nguyên. Khóa/mở khóa lặp lại là idempotent: trả trạng thái hiện tại, không ghi nhật ký.
 */
@Service
public class AccountAdminService {

    private final UserRepository users;
    private final AccessRepository access;
    private final ProfileService profiles;
    private final SessionService sessions;
    private final RbacService rbac;
    private final AuditRecorder audit;

    AccountAdminService(UserRepository users, AccessRepository access, ProfileService profiles, SessionService sessions,
                        RbacService rbac, AuditRecorder audit) {
        this.users = users;
        this.access = access;
        this.profiles = profiles;
        this.sessions = sessions;
        this.rbac = rbac;
        this.audit = audit;
    }

    /** Mọi tài khoản, id giảm dần; role lọc theo mã (STUDENT hoặc role nhân sự), status ACTIVE|LOCKED|DELETED, kind STAFF|STUDENT. */
    @Transactional(readOnly = true)
    public CursorPage<AccountView> list(String q, String kind, String role, String status, String page, String limit, String cursor) {
        var at = ListPage.of(page, limit, cursor, 20, 100);
        String st = blankToNull(status);
        if (st != null && !st.equals("ACTIVE") && !st.equals("LOCKED") && !st.equals("DELETED")) {
            throw ApiException.invalid("status", "account_status_invalid");
        }
        String group = blankToNull(kind);
        if (group != null && !group.equals("STAFF") && !group.equals("STUDENT")) {
            throw ApiException.invalid("kind", "account_kind_invalid");
        }
        String key = blankToNull(LikePattern.contains(q));
        String code = blankToNull(role);
        var rows = access.accountPage(Cursors.decode(at.cursor()), group, code, st, key, at.fetch(), at.offset());
        return at.result(rows, r -> Cursors.encode(((Number) r[0]).longValue()), () -> access.countAccounts(group, code, st, key), this::accountViews);
    }

    private List<AccountView> accountViews(List<Object[]> page) {
        Map<Long, List<String>> rolesOf = new HashMap<>();
        if (!page.isEmpty()) {
            for (Object[] r : access.roleCodesOfUsers(page.stream().map(r -> ((Number) r[0]).longValue()).toList())) {
                rolesOf.computeIfAbsent(((Number) r[0]).longValue(), k -> new ArrayList<>()).add((String) r[1]);
            }
        }
        return page.stream().map(r -> {
            long id = ((Number) r[0]).longValue();
            return new AccountView(id, (String) r[5], EmailMask.mask((String) r[1]), (String) r[2], rolesOf.getOrDefault(id, List.of()), (String) r[3], toInstant(r[4]));
        }).toList();
    }

    /** Email đủ cho form sửa: danh sách chỉ trả bản che. */
    @Transactional(readOnly = true)
    public AccountView detail(long id) {
        return view(require(id));
    }

    @Transactional
    public AccountView lock(long id, String reason) {
        if (id == actor()) {
            throw ApiException.of(HttpStatus.CONFLICT, "self_lock");
        }
        User user = requireNotDeleted(id);
        if (user.lock()) {
            users.saveAndFlush(user);
            rbac.requireSomeoneCanManageRbac(); // rollback cả khóa nếu đây là quản trị viên cuối cùng
            sessions.revokeAll(id);
            audit.record("LOCK", "USER", id, Map.of("status", "ACTIVE"), Map.of("status", "LOCKED"), reason.strip());
        }
        return masked(view(user));
    }

    @Transactional
    public AccountView unlock(long id) {
        if (id == actor()) { // phòng hờ: người bị khóa không được tự mở
            throw ApiException.of(HttpStatus.CONFLICT, "self_unlock");
        }
        User user = requireNotDeleted(id);
        if (user.unlock()) {
            audit.record("UNLOCK", "USER", id, Map.of("status", "LOCKED"), Map.of("status", "ACTIVE"));
        }
        return masked(view(user));
    }

    private User require(long id) {
        return users.findById(id).orElseThrow(() -> ApiException.of(HttpStatus.NOT_FOUND, "user_not_found"));
    }

    /** Tài khoản học viên đã tự xóa không khóa hay mở khóa được (mở khóa sẽ làm nó hoạt động lại). */
    User requireNotDeleted(long id) {
        // Mọi đường ghi: khóa trước lần nạp đầu tiên để không trộn với bản ghi của bên kia. Khóa cả người thao tác vì nhật ký có
        // khóa ngoại tới họ: hai quản trị viên sửa nhau sẽ deadlock nếu mỗi bên chỉ giữ dòng của người kia.
        users.lockRows(List.of(id, actor()));
        User user = require(id);
        if (user.isDeleted()) {
            throw ApiException.of(HttpStatus.CONFLICT, "account_deleted");
        }
        return user;
    }

    /** Khóa, mở khóa trả dòng cho danh sách nên che như danh sách. */
    private static AccountView masked(AccountView v) {
        return new AccountView(v.id(), v.username(), EmailMask.mask(v.email()), v.displayName(), v.roles(), v.status(), v.createdAt());
    }

    AccountView view(User u) {
        return new AccountView(u.getId(), u.isDeleted() ? u.getDeletedUsername() : u.getUsername(),
                u.isDeleted() ? u.getDeletedEmail() : u.getEmail(), profiles.displayName(u.getId()), access.roleCodesOf(u.getId()),
                u.getStatus().name(), u.getCreatedAt());
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    /** Native query: PostgreSQL trả Instant/OffsetDateTime, H2 trả Timestamp. */
    private static Instant toInstant(Object o) {
        if (o instanceof Timestamp t) {
            return t.toInstant();
        }
        if (o instanceof java.time.OffsetDateTime d) {
            return d.toInstant();
        }
        return (Instant) o;
    }

    static long actor() {
        return CurrentUser.id(SecurityContextHolder.getContext().getAuthentication());
    }
}
