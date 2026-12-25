package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.exercise.api.BankReader;
import com.pps.smartenglish.exercise.api.BankReader.PlacementBank;
import com.pps.smartenglish.placement.domain.PlacementLink;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.CreateLink;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.CreatedLink;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.LinkAttempt;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.LinkRow;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Quản trị link làm bài (15.4): tạo, xem ai đã dùng, thu hồi. Theo cách của link kích hoạt. */
@Service
public class AdminPlacementLinkService {

    private static final int MAX_USES = 1000;
    private static final Duration DEFAULT_TTL = Duration.ofDays(30);

    private final PlacementLinkRepository links;
    private final AdminPlacementResultRepository results;
    private final BankReader banks;
    private final AuditRecorder audit;
    private final Clock clock;
    private final String baseUrl;

    AdminPlacementLinkService(PlacementLinkRepository links, AdminPlacementResultRepository results, BankReader banks,
                              AuditRecorder audit, Clock clock, @Value("${app.base-url}") String baseUrl) {
        this.links = links;
        this.results = results;
        this.banks = banks;
        this.audit = audit;
        this.clock = clock;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    /** Mã thô chỉ nằm trong URL trả về đúng một lần; DB chỉ lưu hash, nhật ký không chứa mã. */
    @Transactional
    public CreatedLink create(long adminId, CreateLink req) {
        Instant now = Instant.now(clock);
        int maxUses = req.maxUses() == null ? 1 : req.maxUses();
        if (maxUses < 0 || maxUses > MAX_USES) {
            throw ApiException.invalid("maxUses", "placement_link_uses_range");
        }
        Instant expiresAt = req.expiresAt() == null ? now.plus(DEFAULT_TTL) : req.expiresAt();
        if (!expiresAt.isAfter(now)) {
            throw ApiException.invalid("expiresAt", "expires_in_future");
        }
        AdminDates.requireNear("expiresAt", expiresAt, now);
        if (!banks.isPublishedPlacement(req.testId())) {
            throw ApiException.invalid("testId", "placement_link_test_unpublished");
        }
        String note = req.note() == null || req.note().isBlank() ? null : req.note().replace("\u0000", "").strip();
        String token = PlacementTokens.generate();
        var link = links.save(new PlacementLink(PlacementTokens.hash(token), req.testId(), maxUses, expiresAt, note, adminId));
        var after = new LinkedHashMap<String, Object>();
        after.put("testId", req.testId());
        after.put("maxUses", maxUses);
        after.put("expiresAt", expiresAt);
        after.put("note", note);
        audit.record("LINK_CREATE", "PLACEMENT_LINK", link.getId(), null, after);
        return new CreatedLink(link.getId(), baseUrl + "/kiem-tra-dau-vao?link=" + token);
    }

    @Transactional(readOnly = true)
    public CursorPage<LinkRow> list(String q, String page, String limit) {
        var at = AdminPages.of(page, limit);
        String note = LikePattern.contains(q);
        List<Long> matching = List.of(-1L); // IN () rỗng không hợp lệ
        if (!note.isEmpty()) {
            var key = q.strip().toLowerCase();
            var ids = banks.placementBanks(links.findBankIds()).values().stream()
                    .filter(b -> b.title().toLowerCase().contains(key)).map(PlacementBank::id).toList();
            matching = ids.isEmpty() ? matching : ids;
        }
        var found = links.search(note, matching, PageRequest.of(at.index(), at.size(), Sort.by(Sort.Direction.DESC, "id")));
        return new CursorPage<>(rows(found.getContent()), null, found.getTotalElements());
    }

    @Transactional(readOnly = true)
    public LinkRow get(long id) {
        return rows(List.of(find(id))).getFirst();
    }

    @Transactional(readOnly = true)
    public CursorPage<LinkAttempt> attempts(long id, String page, String limit) {
        find(id);
        var at = AdminPages.of(page, limit);
        var filter = new Filter(null, null, id, null, null, null);
        Instant now = Instant.now(clock);
        var data = results.search(filter, now, Long.MAX_VALUE, at.size(), at.offset()).stream()
                .map(r -> new LinkAttempt(r.id(), r.fullName(), VnPhone.mask(r.phone()), r.startedAt(), r.status())).toList();
        return new CursorPage<>(data, null, results.count(filter, now));
    }

    /** Gọi lại vẫn 200 và giữ thời điểm đầu. Lượt đã bắt đầu vẫn làm tiếp được. */
    @Transactional
    public LinkRow revoke(long id) {
        var link = find(id);
        link.revoke(Instant.now(clock));
        links.save(link);
        audit.record("LINK_REVOKE", "PLACEMENT_LINK", id, null, Map.of("revokedAt", link.getRevokedAt()));
        return rows(List.of(link)).getFirst();
    }

    private PlacementLink find(long id) {
        return links.findById(id).orElseThrow(() -> ApiException.of(HttpStatus.NOT_FOUND, "placement_link_not_found"));
    }

    private List<LinkRow> rows(List<PlacementLink> found) {
        var byId = banks.placementBanks(found.stream().map(PlacementLink::getBankId).distinct().toList());
        return found.stream().map(l -> new LinkRow(l.getId(), l.getBankId(), byId.get(l.getBankId()).title(), l.getMaxUses(),
                l.getUsedCount(), l.getExpiresAt(), l.getRevokedAt(), l.getNote(), l.getCreatedAt())).toList();
    }
}
