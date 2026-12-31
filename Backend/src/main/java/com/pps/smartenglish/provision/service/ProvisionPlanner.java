package com.pps.smartenglish.provision.service;

import com.pps.smartenglish.auth.service.StudentAccounts;
import com.pps.smartenglish.auth.service.StudentAccounts.Existing;
import com.pps.smartenglish.auth.service.Usernames;
import com.pps.smartenglish.catalog.domain.ContentStatus;
import com.pps.smartenglish.catalog.domain.Course;
import com.pps.smartenglish.catalog.repository.CourseRepository;
import com.pps.smartenglish.classroom.service.ClassPlacements;
import com.pps.smartenglish.classroom.service.ClassPlacements.Target;
import com.pps.smartenglish.commerce.service.CourseAccessGrants;
import com.pps.smartenglish.commerce.service.CourseAccessGrants.Outcome;
import com.pps.smartenglish.provision.dto.ProvisionDtos.Batch;
import com.pps.smartenglish.provision.dto.ProvisionDtos.Delivery;
import com.pps.smartenglish.provision.dto.ProvisionDtos.StudentRow;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.error.Msg;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/**
 * Kiểm một lô FR-CLS-08 và dựng kế hoạch từng dòng (luật ở partner-school-spec mục 4, 5). Chỉ đọc; bước ghi chạy lại hàm này
 * trong transaction với lớp đã khóa nên kết quả xem trước và kết quả ghi theo cùng một luật.
 */
@Service
class ProvisionPlanner {

    static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    static final int MAX_YEARS = 5;
    private static final int MAX_AGE = 120;
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final DateTimeFormatter VN_DATE = DateTimeFormatter.ofPattern("d/M/uuuu").withResolverStyle(ResolverStyle.STRICT);

    enum Status { NEW, EXISTING, UNCHANGED, ERROR }

    enum Placement { PLACE, ALREADY, NONE }

    enum Credential { INVITE, TEMP_PASSWORD, NONE }

    record RowPlan(int row, String username, String email, String fullName, LocalDate dateOfBirth, Long userId, Status status, Outcome access,
                   Placement placement, Credential credential, Msg error) {

        boolean writes() {
            return status == Status.NEW || status == Status.EXISTING;
        }
    }

    record Plan(Course course, Target target, Instant accessUntil, List<RowPlan> rows, Msg batchError) {

        long count(Status s) {
            return rows.stream().filter(r -> r.status() == s).count();
        }
    }

    private final CourseRepository courses;
    private final ClassPlacements placements;
    private final StudentAccounts accounts;
    private final CourseAccessGrants grants;
    private final Clock clock;

    ProvisionPlanner(CourseRepository courses, ClassPlacements placements, StudentAccounts accounts, CourseAccessGrants grants, Clock clock) {
        this.courses = courses;
        this.placements = placements;
        this.accounts = accounts;
        this.grants = grants;
        this.clock = clock;
    }

    LocalDate today() {
        return LocalDate.now(clock.withZone(VN));
    }

    /** lockClass: khóa dòng lớp tới hết transaction (bước ghi). */
    Plan plan(Batch b, boolean lockClass) {
        Course course = courses.findById(b.courseId()).filter(c -> ContentStatus.PUBLISHED.equals(c.getStatus()))
                .orElseThrow(() -> ApiException.invalid("courseId", "course_not_published"));
        LocalDate today = today();
        if (!b.accessUntil().isAfter(today) || b.accessUntil().isAfter(today.plusYears(MAX_YEARS))) {
            throw ApiException.invalid("accessUntil", "access_until_range", MAX_YEARS);
        }
        Target target = b.classId() == null ? null : target(b, course, lockClass);
        Instant until = b.accessUntil().plusDays(1).atStartOfDay(VN).toInstant(); // hết ngày đã chọn theo giờ Việt Nam
        Instant now = clock.instant();

        List<Parsed> parsed = b.rows().stream().map(r -> parse(r, today)).toList();
        Set<String> usernames = new LinkedHashSet<>();
        Set<String> emails = new LinkedHashSet<>();
        parsed.stream().filter(p -> p.error == null).forEach(p -> {
            usernames.add(p.username);
            if (p.email != null) {
                emails.add(p.email);
            }
        });
        Map<String, Existing> existing = accounts.findByUsernames(usernames);
        Map<String, Existing> byEmail = accounts.findByEmails(emails);
        Map<Long, Long> activeClass = target == null ? Map.of()
                : placements.activeClassOf(existing.values().stream().map(Existing::id).toList(), course.getId());

        Map<Long, Outcome> accessOf = grants.preview(existing.values().stream().map(Existing::id).toList(), course.getId(), until, now);

        Map<String, Integer> firstRow = new HashMap<>();
        Map<String, Integer> firstEmailRow = new HashMap<>();
        List<RowPlan> rows = new ArrayList<>();
        Delivery delivery = b.deliveryOrDefault();
        for (Parsed p : parsed) {
            if (p.error != null) {
                rows.add(error(p, p.error));
                continue;
            }
            Integer dup = firstRow.putIfAbsent(p.username, p.row);
            if (dup != null) {
                rows.add(error(p, Msg.of("row_username_duplicate", dup)));
                continue;
            }
            Integer dupEmail = p.email == null ? null : firstEmailRow.putIfAbsent(p.email, p.row);
            if (dupEmail != null) {
                rows.add(error(p, Msg.of("row_email_duplicate", dupEmail)));
                continue;
            }
            Existing ex = existing.get(p.username);
            Existing owner = p.email == null ? null : byEmail.get(p.email);
            if (owner != null && (ex == null || owner.id() != ex.id())) {
                rows.add(error(p, Msg.of("row_email_owned", owner.username())));
                continue;
            }
            if (ex == null) {
                if (p.fullName == null) {
                    rows.add(error(p, Msg.of("row_full_name_missing")));
                    continue;
                }
                Credential cred = credential(delivery);
                if (cred == Credential.INVITE && p.email == null) {
                    rows.add(error(p, Msg.of("row_invite_needs_email")));
                    continue;
                }
                rows.add(new RowPlan(p.row, p.username, p.email, p.fullName, p.dob, null, Status.NEW, Outcome.CREATED,
                        target == null ? Placement.NONE : Placement.PLACE, cred, null));
                continue;
            }
            if (ex.kind() == StudentAccounts.Kind.STAFF) {
                rows.add(error(p, Msg.of("row_staff_account")));
                continue;
            }
            if (p.email != null && !p.email.equals(ex.email())) {
                rows.add(error(p, Msg.of("row_email_mismatch", ex.username())));
                continue;
            }
            if (ex.kind() == StudentAccounts.Kind.LOCKED) {
                rows.add(error(p, Msg.of("account_is_locked")));
                continue;
            }
            Placement placement = Placement.NONE;
            if (target != null) {
                Long current = activeClass.get(ex.id());
                if (current != null && current != target.id()) {
                    rows.add(error(p, Msg.of("row_in_other_class")));
                    continue;
                }
                placement = current == null ? Placement.PLACE : Placement.ALREADY;
            }
            Outcome access = accessOf.get(ex.id());
            Credential cred = ex.setupPending() && b.reissuePending() ? credential(delivery) : Credential.NONE;
            if (cred == Credential.INVITE && ex.email() == null) {
                rows.add(error(p, Msg.of("row_reissue_needs_email")));
                continue;
            }
            boolean changes = access != Outcome.UNCHANGED || placement == Placement.PLACE || cred != Credential.NONE;
            rows.add(new RowPlan(p.row, ex.username(), ex.email(), p.fullName, p.dob, ex.id(), changes ? Status.EXISTING : Status.UNCHANGED,
                    access, placement, cred, null));
        }
        return new Plan(course, target, until, rows, capacityError(target, rows));
    }

    private Target target(Batch b, Course course, boolean lock) {
        if (!Course.CLASS_BASED.equals(course.getDeliveryMode())) {
            throw ApiException.invalid("classId", "class_self_study");
        }
        Target t = lock ? placements.lock(b.classId())
                : placements.find(b.classId()).orElseThrow(() -> ApiException.invalid("classId", "class_not_found"));
        if (t.courseId() != course.getId()) {
            throw ApiException.invalid("classId", "class_course_mismatch");
        }
        if (!t.open()) {
            throw ApiException.invalid("classId", "class_closed");
        }
        return t;
    }

    private static Msg capacityError(Target target, List<RowPlan> rows) {
        if (target == null) {
            return null;
        }
        long need = rows.stream().filter(r -> r.placement() == Placement.PLACE).count();
        if (need > target.freeSeats()) {
            return Msg.of("class_seats_short", target.name(), target.freeSeats(), need);
        }
        return null;
    }

    private static Credential credential(Delivery d) {
        return d == Delivery.TEMP_PASSWORD ? Credential.TEMP_PASSWORD : Credential.INVITE;
    }

    private static RowPlan error(Parsed p, Msg message) {
        return new RowPlan(p.row, p.username, p.email, p.fullName, p.dob, null, Status.ERROR, null, Placement.NONE, Credential.NONE, message);
    }

    private record Parsed(int row, String username, String email, String fullName, LocalDate dob, Msg error) {}

    private static Parsed parse(StudentRow r, LocalDate today) {
        int row = r.row() == null ? 0 : r.row();
        String username = Usernames.normalize(r.username());
        String email = r.email() == null || r.email().isBlank() ? null : r.email().strip().toLowerCase(Locale.ROOT);
        String name = r.fullName() == null || r.fullName().isBlank() ? null : r.fullName().strip().replaceAll("\\s+", " ");
        Msg err = null;
        if (username == null) {
            err = Msg.of("row_username_missing");
        } else if (!Usernames.valid(username)) {
            err = Msg.of("username_invalid");
        } else if (email != null && (email.length() > 255 || !EMAIL.matcher(email).matches())) {
            err = Msg.of("email_format_invalid");
        } else if (name != null && name.length() > 100) {
            err = Msg.of("row_full_name_too_long");
        }
        LocalDate dob = null;
        if (err == null && r.dateOfBirth() != null && !r.dateOfBirth().isBlank()) {
            dob = date(r.dateOfBirth().strip());
            if (dob == null) {
                err = Msg.of("date_of_birth_format");
            } else if (dob.isAfter(today) || Period.between(dob, today).getYears() > MAX_AGE) {
                err = Msg.of("date_of_birth_invalid");
            }
        }
        return new Parsed(row, username, email, name, dob, err);
    }

    private static LocalDate date(String s) {
        try {
            return s.contains("-") ? LocalDate.parse(s) : LocalDate.parse(s, VN_DATE);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
