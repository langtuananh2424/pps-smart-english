package com.pps.smartenglish.placement.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.auth.service.PermissionService;
import com.pps.smartenglish.exercise.api.BankReader;
import com.pps.smartenglish.exercise.api.BankReader.PlacementBank;
import com.pps.smartenglish.placement.domain.CefrLevel;
import com.pps.smartenglish.placement.dto.AdminPlacementDtos.SessionOption;
import com.pps.smartenglish.placement.dto.AdminPlacementDtos.SessionRef;
import com.pps.smartenglish.placement.dto.AdminPlacementDtos.ResultDetail;
import com.pps.smartenglish.placement.dto.AdminPlacementDtos.ResultRow;
import com.pps.smartenglish.placement.dto.AdminPlacementDtos.TestOption;
import com.pps.smartenglish.placement.dto.PlacementDtos.SkillResult;
import com.pps.smartenglish.placement.repository.AdminPlacementResultRepository;
import com.pps.smartenglish.placement.repository.PlacementAttemptRepository;
import com.pps.smartenglish.placement.repository.AdminPlacementResultRepository.Filter;
import com.pps.smartenglish.placement.repository.AdminPlacementResultRepository.SessionUsed;
import com.pps.smartenglish.placement.repository.AdminPlacementResultRepository.Row;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.web.CursorPage;
import com.pps.smartenglish.shared.web.Cursors;
import com.pps.smartenglish.shared.web.LikePattern;
import com.pps.smartenglish.shared.web.ListPage;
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
    private static final int MAX_SESSION_OPTIONS = 200;
    private static final Pattern DIGITS = Pattern.compile("\\+?\\d+");
    private static final Set<String> STATUSES = Set.of("IN_PROGRESS", "GRADING", "DONE");
    private static final TypeReference<Map<String, SkillResult>> SKILLS = new TypeReference<>() {};

    private final AdminPlacementResultRepository results;
    private final PlacementProgress progress;
    private final PlacementResultService attemptResults;
    private final PlacementAttemptRepository attempts;
    private final PermissionService permissions;
    private final BankReader banks;
    private final ObjectMapper mapper;

    AdminPlacementResultService(AdminPlacementResultRepository results, PlacementProgress progress, PlacementResultService attemptResults,
                                PlacementAttemptRepository attempts, PermissionService permissions, BankReader banks,
                                ObjectMapper mapper) {
        this.results = results;
        this.progress = progress;
        this.attemptResults = attemptResults;
        this.attempts = attempts;
        this.permissions = permissions;
        this.banks = banks;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public CursorPage<ResultRow> search(String q, String testId, String sessionId, String status, String page, String limit,
                                        String cursor) {
        var at = ListPage.of(page, limit, cursor, DEFAULT_LIMIT, MAX_LIMIT);
        var filter = filter(q, testId, sessionId, status);
        var rows = results.search(filter, Cursors.decode(at.cursor()), at.fetch(), at.offset());
        return at.result(rows, r -> Cursors.encode(r.id()), () -> results.count(filter), this::toRows);
    }

    @Transactional(readOnly = true)
    public List<TestOption> tests() {
        var ids = results.testIds();
        var byId = banks.placementBanks(ids);
        return ids.stream().filter(byId::containsKey).map(id -> new TestOption(id, byId.get(id).title())).toList();
    }

    @Transactional(readOnly = true)
    public List<SessionOption> sessions() {
        var used = results.usedSessions(MAX_SESSION_OPTIONS);
        var byId = banks.placementBanks(used.stream().map(SessionUsed::testId).distinct().toList());
        return used.stream().map(s -> new SessionOption(s.id(), s.name(), byId.get(s.testId()).title())).toList();
    }

    @Transactional(readOnly = true)
    public ResultDetail detail(long id, long viewerId) {
        var r = results.find(id).orElseThrow(() -> ApiException.of(HttpStatus.NOT_FOUND, "attempt_not_found"));
        var bank = banks.placementBanks(List.of(r.testId())).get(r.testId());
        var attempt = attempts.findById(id).orElseThrow(PlacementAccess::notFound);
        var manual = attemptResults.manualSkills(attempt);
        String code = r.examCode() != null && permissions.has(viewerId, "student.support") ? r.examCode() : null;
        var steps = r.stepped() && "IN_PROGRESS".equals(r.status()) ? PlacementStates.views(progress.steps(id)) : null;
        return new ResultDetail(r.id(), r.fullName(), r.phone(), VnPhone.mask(r.phone()), r.testId(), bank.title(), bank.kind(),
                r.guest(), r.status(), r.startedAt(), r.submittedAt(), r.overallBand(), level(r),
                skills(mapper, r.id(), r.skillResults()), session(r), attempt.isPartial(), manual, attemptResults.pendingSkills(attempt, manual), code, steps);
    }

    private List<ResultRow> toRows(List<Row> rows) {
        Map<Long, PlacementBank> byId = banks.placementBanks(rows.stream().map(Row::testId).distinct().toList());
        return rows.stream().map(r -> {
            var bank = byId.get(r.testId());
            return new ResultRow(r.id(), r.fullName(), VnPhone.mask(r.phone()), r.testId(), bank.title(), bank.kind(), r.guest(),
                    r.status(), r.startedAt(), r.submittedAt(), r.overallBand(), level(r), session(r));
        }).toList();
    }

    private static SessionRef session(Row r) {
        return r.sessionId() == null ? null : new SessionRef(r.sessionId(), r.sessionName());
    }

    private static Filter filter(String q, String testId, String sessionId, String status) {
        Long test = optionalId("testId", testId);
        Long session = optionalId("sessionId", sessionId);
        String state = status == null || status.isBlank() ? null : status;
        if (state != null && !STATUSES.contains(state)) {
            throw ApiException.invalid("status", "placement_status_invalid");
        }
        String name = q == null ? "" : PlacementContact.normalizeName(q);
        if (name.isEmpty()) {
            return new Filter(test, session, state, null, null);
        }
        String compact = VnPhone.stripSeparators(name);
        if (!DIGITS.matcher(compact).matches()) {
            return new Filter(test, session, state, LikePattern.contains(name), null);
        }
        return new Filter(test, session, state, null, phoneDigits(compact));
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
