package com.pps.smartenglish.provision.service;

import com.pps.smartenglish.auth.service.PermissionService;
import com.pps.smartenglish.auth.service.StudentAccounts;
import com.pps.smartenglish.auth.service.StudentAccounts.TempPassword;
import com.pps.smartenglish.catalog.domain.ContentStatus;
import com.pps.smartenglish.catalog.repository.CourseRepository;
import com.pps.smartenglish.classroom.service.ClassPlacements;
import com.pps.smartenglish.commerce.service.CourseAccessGrants;
import com.pps.smartenglish.commerce.service.CourseAccessGrants.Outcome;
import com.pps.smartenglish.provision.dto.ProvisionDtos.Batch;
import com.pps.smartenglish.provision.dto.ProvisionDtos.CheckResult;
import com.pps.smartenglish.provision.dto.ProvisionDtos.CourseOption;
import com.pps.smartenglish.provision.dto.ProvisionDtos.Mode;
import com.pps.smartenglish.provision.dto.ProvisionDtos.Preview;
import com.pps.smartenglish.provision.dto.ProvisionDtos.RowResult;
import com.pps.smartenglish.provision.dto.ProvisionDtos.Summary;
import com.pps.smartenglish.provision.excel.StudentSheetReader;
import com.pps.smartenglish.provision.service.ProvisionPlanner.Credential;
import com.pps.smartenglish.provision.service.ProvisionPlanner.Placement;
import com.pps.smartenglish.provision.service.ProvisionPlanner.Plan;
import com.pps.smartenglish.provision.service.ProvisionPlanner.RowPlan;
import com.pps.smartenglish.provision.service.ProvisionPlanner.Status;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.error.ErrorMessages;
import com.pps.smartenglish.shared.web.EmailMask;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * FR-CLS-08 (D-206): đọc file, kiểm lô, ghi lô. Ghi gồm tạo tài khoản, cấp hạn học, xếp lớp, giao thông tin đăng nhập, trong
 * một transaction có khóa dòng lớp. Mật khẩu tạm băm sẵn ngoài transaction (BCrypt chậm) và chỉ trả về trong body lần ghi này.
 */
@Service
public class StudentProvisionService {

    private final StudentSheetReader reader;
    private final ProvisionPlanner planner;
    private final StudentAccounts accounts;
    private final CourseAccessGrants grants;
    private final ClassPlacements placements;
    private final CourseRepository courses;
    private final AuditRecorder audit;
    private final TransactionTemplate tx;
    private final TransactionTemplate readTx;
    private final PermissionService permissions;
    private final Clock clock;
    private final ErrorMessages messages;

    StudentProvisionService(StudentSheetReader reader, ProvisionPlanner planner, StudentAccounts accounts, CourseAccessGrants grants,
                            ClassPlacements placements, CourseRepository courses, AuditRecorder audit, PlatformTransactionManager txm,
                            PermissionService permissions, Clock clock, ErrorMessages messages) {
        this.messages = messages;
        this.permissions = permissions;
        this.reader = reader;
        this.planner = planner;
        this.accounts = accounts;
        this.grants = grants;
        this.placements = placements;
        this.courses = courses;
        this.audit = audit;
        this.tx = new TransactionTemplate(txm);
        this.readTx = new TransactionTemplate(txm);
        this.readTx.setReadOnly(true);
        this.clock = clock;
    }

    public long maxFileBytes() {
        return reader.maxFileBytes();
    }

    public Preview preview(byte[] file) {
        return reader.read(file);
    }

    public List<CourseOption> courses() {
        return courses.findByStatusOrderByIdAsc(ContentStatus.PUBLISHED).stream()
                .map(c -> new CourseOption(c.getId(), c.getTitle(), c.getDeliveryMode())).toList();
    }

    public CheckResult check(Batch b) {
        return result(readTx.execute(s -> planner.plan(b, false)), false, Map.of());
    }

    /** written=false: không ghi gì (lỗi cả lô, hoặc có dòng lỗi ở chế độ tất cả hoặc không, hoặc không có gì để ghi). */
    public CheckResult confirm(long callerId, Batch b) {
        // Xếp lớp là việc của class.manage (FR-CLS-03); role tùy chỉnh chỉ có student.provision thì chỉ cấp tài khoản và khóa.
        if (b.classId() != null && !permissions.has(callerId, "class.manage")) {
            throw ApiException.of(HttpStatus.FORBIDDEN, "forbidden").message("class_assign_forbidden");
        }
        Plan draft = readTx.execute(s -> planner.plan(b, false));
        if (blocked(draft, b)) {
            return result(draft, false, Map.of());
        }
        // Băm trước theo bản nháp; nếu lúc ghi cần nhiều hơn (dữ liệu vừa đổi) thì băm thêm trong transaction.
        Deque<TempPassword> pool = new ArrayDeque<>(accounts.newTempPasswords(tempCount(draft)));
        try {
            return tx.execute(s -> write(callerId, b, pool));
        } catch (DataIntegrityViolationException e) {
            throw ApiException.of(HttpStatus.CONFLICT, "provision_conflict");
        }
    }

    private CheckResult write(long callerId, Batch b, Deque<TempPassword> pool) {
        Plan plan = planner.plan(b, true);
        if (blocked(plan, b)) {
            return result(plan, false, Map.of());
        }
        accounts.lockAll(plan.rows().stream().filter(r -> r.writes() && r.userId() != null).map(RowPlan::userId).toList());
        Instant now = clock.instant();
        Map<String, String> passwords = new HashMap<>();
        List<Long> userIds = new ArrayList<>();
        for (RowPlan r : plan.rows()) {
            if (!r.writes()) {
                continue;
            }
            long userId = r.userId() != null ? r.userId() : accounts.create(r.username(), r.email(), r.fullName(), r.dateOfBirth());
            userIds.add(userId);
            if (r.access() != Outcome.UNCHANGED) {
                grants.grantUntil(userId, plan.course().getId(), plan.accessUntil(), now);
            }
            if (r.placement() == Placement.PLACE) {
                placements.place(callerId, plan.target().id(), userId);
            }
            if (r.credential() == Credential.TEMP_PASSWORD) {
                TempPassword pw = pool.isEmpty() ? accounts.newTempPasswords(1).get(0) : pool.pop();
                accounts.useTempPassword(userId, pw);
                passwords.put(r.username(), pw.plain());
            } else if (r.credential() == Credential.INVITE) {
                accounts.sendInvite(userId);
            }
        }
        CheckResult result = result(plan, true, passwords);
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("classId", plan.target() == null ? null : plan.target().id());
        after.put("accessUntil", b.accessUntil().toString());
        after.put("delivery", b.deliveryOrDefault().name());
        after.put("mode", b.modeOrDefault().name());
        after.put("reissuePending", b.reissuePending());
        after.put("created", result.summary().created());
        after.put("reused", result.summary().reused());
        after.put("placed", result.summary().placed());
        after.put("credentials", result.summary().credentials());
        after.put("skipped", result.summary().errors());
        after.put("userIds", userIds);
        audit.record("STUDENT_PROVISION", "COURSE", plan.course().getId(), null, after);
        return result;
    }

    private static boolean blocked(Plan p, Batch b) {
        long errors = p.count(Status.ERROR);
        boolean nothing = p.rows().stream().noneMatch(RowPlan::writes);
        return p.batchError() != null || nothing || (errors > 0 && b.modeOrDefault() == Mode.ALL_OR_NOTHING);
    }

    private static int tempCount(Plan p) {
        return (int) p.rows().stream().filter(r -> r.writes() && r.credential() == Credential.TEMP_PASSWORD).count();
    }

    private CheckResult result(Plan p, boolean written, Map<String, String> passwords) {
        // tài khoản có sẵn: email lấy từ DB, người nhập file có thể không được xem
        List<RowResult> rows = p.rows().stream().map(r -> new RowResult(r.row(), r.username(),
                r.userId() == null ? r.email() : EmailMask.mask(r.email()), r.fullName(), r.status().name(),
                r.access() == null ? null : r.access().name(), r.placement().name(), r.credential().name(),
                r.writes() ? passwords.get(r.username()) : null, messages.text(r.error()), r.error() == null ? null : r.error().code())).toList();
        int placed = (int) p.rows().stream().filter(r -> r.status() != Status.ERROR && r.placement() == Placement.PLACE).count();
        int creds = (int) p.rows().stream().filter(r -> r.status() != Status.ERROR && r.credential() != Credential.NONE).count();
        var summary = new Summary(p.rows().size(), (int) p.count(Status.NEW), (int) p.count(Status.EXISTING),
                (int) p.count(Status.UNCHANGED), (int) p.count(Status.ERROR), placed, creds);
        return new CheckResult(summary, rows, messages.text(p.batchError()),
                p.batchError() == null ? null : p.batchError().code(), written);
    }
}
