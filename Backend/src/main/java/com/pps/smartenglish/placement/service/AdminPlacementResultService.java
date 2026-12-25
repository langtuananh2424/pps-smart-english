package com.pps.smartenglish.placement.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.auth.service.PermissionService;
import com.pps.smartenglish.exercise.api.BankReader;
import com.pps.smartenglish.exercise.api.BankReader.PlacementBank;
import com.pps.smartenglish.placement.domain.CefrLevel;
import com.pps.smartenglish.placement.domain.PlacementManualGrade;
import com.pps.smartenglish.placement.dto.AdminPlacementDtos.LinkOption;
import com.pps.smartenglish.placement.dto.AdminPlacementDtos.LinkRef;
import com.pps.smartenglish.placement.dto.AdminPlacementDtos.ResultDetail;
import com.pps.smartenglish.placement.dto.AdminPlacementDtos.ResultRow;
import com.pps.smartenglish.placement.dto.AdminPlacementDtos.TestOption;
import com.pps.smartenglish.placement.dto.PlacementDtos.ManualSkill;
import com.pps.smartenglish.placement.dto.PlacementDtos.SkillResult;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.SessionRef;
import com.pps.smartenglish.placement.repository.AdminPlacementResultRepository;
import com.pps.smartenglish.placement.repository.AdminPlacementResultRepository.Filter;
import com.pps.smartenglish.placement.repository.AdminPlacementResultRepository.LinkUsed;
import com.pps.smartenglish.placement.repository.AdminPlacementResultRepository.Row;
import com.pps.smartenglish.placement.repository.PlacementManualGradeRepository;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.web.CursorPage;
import com.pps.smartenglish.shared.web.Cursors;
import com.pps.smartenglish.shared.web.LikePattern;
import com.pps.smartenglish.shared.web.ListPage;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR-ADM-06, D-262: danh sách che số điện thoại, chi tiết đủ số. */
@Service
public class AdminPlacementResultService {

    private static final int DEFAULT_LIMIT = 20;
    private static final int MAX_LIMIT = 100;
    private static final int MAX_LINK_OPTIONS = 200;
    private static final Pattern DIGITS = Pattern.compile("\\+?\\d+");
    private static final Set<String> STATUSES = Set.of("IN_PROGRESS", "NEED_SESSION", "BOOKED", "WRITING", "GRADING", "DONE");
    private static final TypeReference<Map<String, SkillResult>> SKILLS = new TypeReference<>() {};

    private final AdminPlacementResultRepository results;
    private final PlacementManualGradeRepository grades;
    private final PermissionService permissions;
    private final BankReader banks;
    private final ObjectMapper mapper;
    private final Clock clock;

    AdminPlacementResultService(AdminPlacementResultRepository results, PlacementManualGradeRepository grades,
                                PermissionService permissions, BankReader banks, ObjectMapper mapper, Clock clock) {
        this.results = results;
        this.grades = grades;
        this.permissions = permissions;
        this.banks = banks;
        this.mapper = mapper;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public CursorPage<ResultRow> search(String q, String testId, String sessionId, String linkId, String status, String page,
                                        String limit, String cursor) {
        var at = ListPage.of(page, limit, cursor, DEFAULT_LIMIT, MAX_LIMIT);
        var filter = filter(q, testId, sessionId, linkId, status);
        Instant now = Instant.now(clock);
        var rows = results.search(filter, now, Cursors.decode(at.cursor()), at.fetch(), at.offset());
        return at.result(rows, r -> Cursors.encode(r.id()), () -> results.count(filter, now), this::toRows);
    }

    @Transactional(readOnly = true)
    public List<TestOption> tests() {
        var ids = results.testIds();
        var byId = banks.placementBanks(ids);
        return ids.stream().filter(byId::containsKey).map(id -> new TestOption(id, byId.get(id).title())).toList();
    }

    @Transactional(readOnly = true)
    public List<LinkOption> links() {
        var used = results.usedLinks(MAX_LINK_OPTIONS);
        var byId = banks.placementBanks(used.stream().map(LinkUsed::testId).distinct().toList());
        return used.stream().map(l -> new LinkOption(l.id(), l.note(), byId.get(l.testId()).title())).toList();
    }

    @Transactional(readOnly = true)
    public ResultDetail detail(long id, long viewerId) {
        var r = results.find(id, Instant.now(clock)).orElseThrow(() -> ApiException.of(HttpStatus.NOT_FOUND, "attempt_not_found"));
        var bank = banks.placementBanks(List.of(r.testId())).get(r.testId());
        Map<String, ManualSkill> manual = !r.hasWriting() ? Map.of()
                : grades.findByAttemptIdAndSkill(r.id(), PlacementManualGrade.WRITING).filter(g -> g.getBand() != null)
                        .map(g -> Map.of(g.getSkill(), new ManualSkill(g.getBand(), g.getComment()))).orElse(Map.of());
        var session = r.sessionId() == null ? null : new SessionRef(r.sessionId(), r.sessionStartsAt(), r.sessionEntryUntil());
        String code = r.examCode() != null && permissions.has(viewerId, "student.support") ? r.examCode() : null;
        return new ResultDetail(r.id(), r.fullName(), r.phone(), VnPhone.mask(r.phone()), r.testId(), bank.title(), bank.kind(),
                r.guest(), r.status(), r.startedAt(), r.submittedAt(), r.overallBand(), level(r),
                skills(mapper, r.id(), r.skillResults()), session, manual,
                PlacementResultService.pendingSkills(r.hasWriting(), manual), code, link(r));
    }

    private List<ResultRow> toRows(List<Row> rows) {
        Map<Long, PlacementBank> byId = banks.placementBanks(rows.stream().map(Row::testId).distinct().toList());
        return rows.stream().map(r -> {
            var bank = byId.get(r.testId());
            return new ResultRow(r.id(), r.fullName(), VnPhone.mask(r.phone()), r.testId(), bank.title(), bank.kind(), r.guest(),
                    r.status(), r.startedAt(), r.submittedAt(), r.overallBand(), level(r), link(r));
        }).toList();
    }

    private static LinkRef link(Row r) {
        return r.linkId() == null ? null : new LinkRef(r.linkId(), r.linkNote());
    }

    private static Filter filter(String q, String testId, String sessionId, String linkId, String status) {
        Long test = optionalId("testId", testId);
        Long session = optionalId("sessionId", sessionId);
        Long link = optionalId("linkId", linkId);
        String state = status == null || status.isBlank() ? null : status;
        if (state != null && !STATUSES.contains(state)) {
            throw ApiException.invalid("status", "placement_status_invalid");
        }
        String name = q == null ? "" : PlacementContact.normalizeName(q);
        if (name.isEmpty()) {
            return new Filter(test, session, link, state, null, null);
        }
        String compact = VnPhone.stripSeparators(name);
        if (!DIGITS.matcher(compact).matches()) {
            return new Filter(test, session, link, state, LikePattern.contains(name), null);
        }
        return new Filter(test, session, link, state, null, phoneDigits(compact));
    }

    static Long optionalId(String field, String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(raw);
        } catch (NumberFormatException e) {
            throw ApiException.invalid(field, "integer_required");
        }
    }

    /** +84 hoặc 84 kèm đủ số thì đổi về 0; "84" ở giữa số giữ nguyên. */
    private static String phoneDigits(String compact) {
        if (compact.startsWith("+84")) {
            return "0" + compact.substring(3);
        }
        if (compact.startsWith("84") && compact.length() == 11) {
            return "0" + compact.substring(2);
        }
        return compact.startsWith("+") ? compact.substring(1) : compact;
    }

    private static CefrLevel level(Row r) {
        return r.overallLevel() == null ? null : CefrLevel.valueOf(r.overallLevel());
    }

    static Map<String, SkillResult> skills(ObjectMapper mapper, long attemptId, String json) {
        if (json == null) {
            return Map.of();
        }
        try {
            return mapper.readValue(json, SKILLS);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Invalid skill_results of placement attempt " + attemptId, e);
        }
    }
}
