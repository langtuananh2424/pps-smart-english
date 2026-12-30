package com.pps.smartenglish.placement.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.auth.service.PermissionService;
import com.pps.smartenglish.exercise.api.BankReader;
import com.pps.smartenglish.exercise.api.BankReader.PlacementBank;
import com.pps.smartenglish.placement.domain.PlacementLink;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.SessionAttempt;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.SessionInput;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.SessionRow;
import com.pps.smartenglish.placement.repository.AdminPlacementResultRepository;
import com.pps.smartenglish.placement.repository.AdminPlacementResultRepository.Filter;
import com.pps.smartenglish.placement.repository.PlacementLinkRepository;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.web.CursorPage;
import com.pps.smartenglish.shared.web.LikePattern;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Quản trị ca thi (17.1, 17.5). Sửa ca khóa dòng, cùng khóa với lúc khách trừ số người. */
@Service
public class AdminPlacementSessionService {

    private static final int MAX_USES = 1000;
    private static final int MAX_LISTENS = 10;
    private static final Duration DEFAULT_TTL = Duration.ofDays(30);

    private final PlacementLinkRepository links;
    private final AdminPlacementResultRepository results;
    private final BankReader banks;
    private final PermissionService permissions;
    private final PlacementPlan planner;
    private final PlacementStartService start;
    private final AuditRecorder audit;
    private final Clock clock;
    private final String baseUrl;
    private final int defaultCapacity;

    AdminPlacementSessionService(PlacementLinkRepository links, AdminPlacementResultRepository results, BankReader banks,
                                 PermissionService permissions, PlacementPlan planner, PlacementStartService start,
                                 AuditRecorder audit, Clock clock,
                                 @Value("${app.base-url}") String baseUrl,
                                 @Value("${app.placement.session-capacity:10}") int defaultCapacity) {
        this.links = links;
        this.results = results;
        this.banks = banks;
        this.permissions = permissions;
        this.planner = planner;
        this.start = start;
        this.audit = audit;
        this.clock = clock;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.defaultCapacity = defaultCapacity;
    }

    @Transactional
    public SessionRow create(long adminId, SessionInput req) {
        if (req.testId() == null) {
            throw ApiException.invalid("testId", "required");
        }
        if (!banks.isPublishedPlacement(req.testId())) {
            throw ApiException.invalid("testId", "placement_link_test_unpublished");
        }
        String token = PlacementTokens.generate(); // nhật ký, log không chứa mã
        var link = new PlacementLink(PlacementTokens.hash(token), token, req.testId(), adminId);
        Instant now = Instant.now(clock);
        Instant expiresAt = req.expiresAt() == null ? now.plus(DEFAULT_TTL) : requireFuture(req.expiresAt(), now);
        link.configure(name(req.name()), maxUses(req.maxUses(), defaultCapacity), expiresAt, skillOrder(req.skillOrder()));
        link.limitListening(listenLimit(req.listenLimit(), planner.listenLimit(link)));
        applyRoom(link, req.roomUrl());
        applySkills(link, req.skills());
        links.save(link);
        audit.record("CREATE", "PLACEMENT_SESSION", link.getId(), null, snapshot(link));
        return row(link, adminId);
    }

    @Transactional
    public SessionRow update(long adminId, long id, SessionInput req) {
        var link = lock(id);
        if (req.testId() != null && !req.testId().equals(link.getBankId())) {
            throw ApiException.invalid("testId", "placement_session_test_fixed");
        }
        int maxUses = maxUses(req.maxUses(), link.getMaxUses());
        if (maxUses != 0 && maxUses < link.getUsedCount()) {
            throw ApiException.of(HttpStatus.CONFLICT, "placement_session_capacity").field("maxUses", "placement_session_capacity");
        }
        Instant expiresAt = link.getExpiresAt();
        // giữ nguyên hạn đã qua thì vẫn sửa được các ô khác
        if (req.expiresAt() != null && !req.expiresAt().truncatedTo(ChronoUnit.MILLIS).equals(expiresAt.truncatedTo(ChronoUnit.MILLIS))) {
            expiresAt = requireFuture(req.expiresAt(), Instant.now(clock));
        }
        var before = snapshot(link);
        link.configure(name(req.name()), maxUses, expiresAt,
                req.skillOrder() == null ? link.getSkillOrder() : skillOrder(req.skillOrder()));
        link.limitListening(listenLimit(req.listenLimit(), planner.listenLimit(link)));
        applyRoom(link, req.roomUrl());
        applySkills(link, req.skills());
        links.save(link);
        audit.record("UPDATE", "PLACEMENT_SESSION", id, before, snapshot(link));
        return row(link, adminId);
    }

    @Transactional
    public SessionRow changeRoom(long viewerId, long id, JsonNode roomUrl) {
        var link = lock(id);
        var before = snapshot(link);
        applyRoom(link, roomUrl);
        links.save(link);
        audit.record("PLACEMENT_SESSION_ROOM", "PLACEMENT_SESSION", id, before, snapshot(link));
        return row(link, viewerId);
    }

    /** Gọi lại vẫn 200 và giữ thời điểm đầu. Lượt đã bắt đầu vẫn làm hết. */
    @Transactional
    public SessionRow close(long adminId, long id) {
        var link = lock(id);
        if (link.getRevokedAt() == null) {
            var before = snapshot(link);
            link.close(Instant.now(clock).truncatedTo(ChronoUnit.MICROS)); // khớp độ chính xác của DB
            links.save(link);
            audit.record("CLOSE", "PLACEMENT_SESSION", id, before, snapshot(link));
        }
        return row(link, adminId);
    }

    @Transactional(readOnly = true)
    public CursorPage<SessionRow> list(long viewerId, String q, String page, String limit) {
        var at = AdminPages.of(page, limit);
        String name = LikePattern.contains(q);
        List<Long> matching = List.of(-1L); // IN () rỗng không hợp lệ
        if (!name.isEmpty()) {
            var key = q.strip().toLowerCase();
            var ids = banks.placementBanks(links.findBankIds()).values().stream()
                    .filter(b -> b.title().toLowerCase().contains(key)).map(PlacementBank::id).toList();
            matching = ids.isEmpty() ? matching : ids;
        }
        var found = links.search(name, matching, PageRequest.of(at.index(), at.size(), Sort.by(Sort.Direction.DESC, "id")));
        return new CursorPage<>(rows(found.getContent(), viewerId), null, found.getTotalElements());
    }

    @Transactional(readOnly = true)
    public SessionRow get(long viewerId, long id) {
        return row(find(id), viewerId);
    }

    @Transactional(readOnly = true)
    public CursorPage<SessionAttempt> attempts(long id, String page, String limit) {
        find(id);
        var at = AdminPages.of(page, limit);
        var filter = new Filter(null, id, null, null, null);
        var data = results.search(filter, Long.MAX_VALUE, at.size(), at.offset()).stream()
                .map(r -> new SessionAttempt(r.id(), r.fullName(), VnPhone.mask(r.phone()), r.startedAt(), r.status())).toList();
        return new CursorPage<>(data, null, results.count(filter));
    }

    private PlacementLink find(long id) {
        return links.findById(id).orElseThrow(AdminPlacementSessionService::notFound);
    }

    private PlacementLink lock(long id) {
        return links.lockById(id).orElseThrow(AdminPlacementSessionService::notFound);
    }

    private static ApiException notFound() {
        return ApiException.of(HttpStatus.NOT_FOUND, "placement_session_not_found");
    }

    private PlacementBank bank(long testId) {
        return banks.placementBanks(List.of(testId)).get(testId);
    }

    private static String name(String raw) {
        return raw.replace("\u0000", "").strip();
    }

    private static int maxUses(Integer requested, int fallback) {
        int uses = requested == null ? fallback : requested;
        if (uses < 0 || uses > MAX_USES) {
            throw ApiException.invalid("maxUses", "placement_session_capacity_range");
        }
        return uses;
    }

    private static int listenLimit(Integer requested, int fallback) {
        int listens = requested == null ? fallback : requested;
        if (listens < 0 || listens > MAX_LISTENS) {
            throw ApiException.invalid("listenLimit", "placement_listen_limit_range");
        }
        return listens;
    }

    private static Instant requireFuture(Instant expiresAt, Instant now) {
        if (!expiresAt.isAfter(now)) {
            throw ApiException.invalid("expiresAt", "expires_in_future");
        }
        AdminDates.requireNear("expiresAt", expiresAt, now);
        return expiresAt;
    }

    /** Null = mặc định. */
    private static String skillOrder(List<String> order) {
        if (order == null || order.isEmpty()) {
            return null;
        }
        var seen = new HashSet<String>();
        if (!order.stream().allMatch(s -> s != null && PlacementParts.ALL.contains(s) && seen.add(s))) {
            throw ApiException.invalid("skillOrder", "placement_skill_order_invalid");
        }
        return String.join(",", order);
    }

    /** Vắng = giữ (ca mới: trống = đủ). Chọn hết kỹ năng đề đang có cũng lưu trống. */
    private void applySkills(PlacementLink link, List<String> requested) {
        if (requested == null) {
            return;
        }
        var seen = new HashSet<String>();
        boolean known = requested.stream().allMatch(s -> s != null && PlacementParts.ALL.contains(s) && seen.add(s));
        var available = start.skillsOf(link.getBankId());
        var chosen = PlacementParts.ALL.stream().filter(s -> seen.contains(s) && available.contains(s)).toList();
        if (!known || chosen.isEmpty()) {
            throw ApiException.invalid("skills", "placement_session_skills_invalid");
        }
        link.chooseSkills(chosen.size() == available.size() ? null : String.join(",", chosen));
    }

    private static void applyRoom(PlacementLink link, JsonNode roomUrl) {
        if (roomUrl == null) {
            return;
        }
        if (!roomUrl.isNull() && !roomUrl.isTextual()) {
            throw RoomUrls.invalid();
        }
        link.changeRoom(RoomUrls.parse(roomUrl.isNull() ? null : roomUrl.asText()));
    }

    /** Nhật ký chỉ ghi có hay không có link phòng; không ghi mã link. */
    private Map<String, Object> snapshot(PlacementLink link) {
        var out = new LinkedHashMap<String, Object>();
        out.put("name", link.getName());
        out.put("testId", link.getBankId());
        out.put("maxUses", link.getMaxUses());
        out.put("expiresAt", link.getExpiresAt());
        out.put("skillOrder", PlacementParts.order(link.getSkillOrder()));
        out.put("listenLimit", planner.listenLimit(link));
        out.put("skills", skills(link));
        out.put("hasRoom", link.getRoomUrl() != null);
        out.put("closedAt", link.getRevokedAt());
        return out;
    }

    private SessionRow row(PlacementLink link, long viewerId) {
        return rows(List.of(link), viewerId).getFirst();
    }

    private List<SessionRow> rows(List<PlacementLink> found, long viewerId) {
        var byId = banks.placementBanks(found.stream().map(PlacementLink::getBankId).distinct().toList());
        boolean manage = permissions.has(viewerId, "cms.manage");
        return found.stream().map(l -> new SessionRow(l.getId(), l.getName(), l.getBankId(), byId.get(l.getBankId()).title(),
                manage && l.getToken() != null ? baseUrl + "/kiem-tra-dau-vao?link=" + l.getToken() : null, l.getRoomUrl(),
                l.getMaxUses(), l.getUsedCount(), l.getExpiresAt(), l.getRevokedAt(), PlacementParts.order(l.getSkillOrder()),
                planner.listenLimit(l), l.getCreatedAt(), skills(l))).toList();
    }

    private static List<String> skills(PlacementLink link) {
        return link.getSkills() == null ? null : List.of(link.getSkills().split(","));
    }
}
