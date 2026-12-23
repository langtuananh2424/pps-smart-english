package com.pps.smartenglish.commerce.service;

import com.pps.smartenglish.auth.service.TokenUtil;
import com.pps.smartenglish.commerce.domain.ActivationLink;
import com.pps.smartenglish.commerce.dto.ActivationLinkDtos.Created;
import com.pps.smartenglish.commerce.dto.ActivationLinkDtos.ProductOption;
import com.pps.smartenglish.commerce.dto.ActivationLinkDtos.Redemption;
import com.pps.smartenglish.commerce.dto.ActivationLinkDtos.Revoked;
import com.pps.smartenglish.commerce.dto.ActivationLinkView;
import com.pps.smartenglish.commerce.dto.CreateActivationLinkRequest;
import com.pps.smartenglish.commerce.repository.ActivationLinkRepository;
import com.pps.smartenglish.commerce.repository.ActivationRedemptionRepository;
import com.pps.smartenglish.commerce.repository.ProductRepository;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.persistence.SqlTimes;
import com.pps.smartenglish.shared.web.CursorPage;
import com.pps.smartenglish.shared.web.Cursors;
import com.pps.smartenglish.shared.web.EmailMask;
import com.pps.smartenglish.shared.web.LikePattern;
import com.pps.smartenglish.shared.web.ListPage;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.Function;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR-COM-04, phía Admin: tạo, xem và thu hồi link kích hoạt. */
@Service
public class ActivationLinkAdminService {

    public static final int DEFAULT_LIMIT = 20;
    public static final int MAX_LIMIT = 100;

    private final ActivationLinkRepository links;
    private final ActivationRedemptionRepository redemptions;
    private final ProductRepository products;
    private final Clock clock;
    private final String baseUrl;
    private final AuditRecorder audit;

    ActivationLinkAdminService(ActivationLinkRepository links, ActivationRedemptionRepository redemptions, ProductRepository products,
                               Clock clock, @Value("${app.base-url}") String baseUrl, AuditRecorder audit) {
        this.links = links;
        this.redemptions = redemptions;
        this.products = products;
        this.clock = clock;
        this.audit = audit;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    /** Mã thô chỉ nằm trong URL trả về đúng một lần; DB chỉ lưu hash và mã không được ghi log. */
    @Transactional
    public Created create(long adminId, CreateActivationLinkRequest req) {
        var product = products.findById(req.productId()).filter(p -> p.isActive())
                .orElseThrow(() -> ApiException.validation("productId", "Sản phẩm không tồn tại hoặc đã ngừng bán"));
        String token = TokenUtil.newToken();
        var link = links.save(new ActivationLink(TokenUtil.hash(token), product.getId(), req.maxUses(), req.expiresAt(),
                req.note(), adminId));
        // mã thô không vào nhật ký, chỉ id link và sản phẩm
        var after = new LinkedHashMap<String, Object>();
        after.put("productId", product.getId());
        after.put("maxUses", req.maxUses());
        after.put("expiresAt", req.expiresAt());
        after.put("note", req.note());
        audit.record("LINK_CREATE", "ACTIVATION_LINK", link.getId(), null, after);
        return new Created(link.getId(), baseUrl + "/activate/" + token);
    }

    @Transactional(readOnly = true)
    public List<ProductOption> productOptions() {
        return products.findActive().stream()
                .map(p -> new ProductOption(p.getId(), p.getName(), p.getType(), p.getAccessDays(), p.getAiQuota()))
                .toList();
    }

    @Transactional(readOnly = true)
    public CursorPage<ActivationLinkView> list(String q, String page, String limit, String cursor) {
        var at = ListPage.of(page, limit, cursor, DEFAULT_LIMIT, MAX_LIMIT);
        String key = LikePattern.contains(q);
        var rows = links.findPage(Cursors.decode(at.cursor()), key, PageRequest.of(at.index(), at.fetch()));
        return at.result(rows, l -> Cursors.encode(l.id()), () -> links.countMatching(key), Function.identity());
    }

    @Transactional(readOnly = true)
    public ActivationLinkView get(long id) {
        return links.findView(id).orElseThrow(ActivationLinkAdminService::notFound);
    }

    /** Ai đã dùng link, mới nhất trước (QT-COM-03). */
    @Transactional(readOnly = true)
    public CursorPage<Redemption> redemptions(long linkId, int limit, String cursor) {
        if (!links.existsById(linkId)) {
            throw notFound();
        }
        List<Redemption> rows = redemptions.findPage(linkId, Cursors.decode(cursor), limit + 1).stream()
                .map(r -> new Redemption(((Number) r[0]).longValue(), ((Number) r[1]).longValue(), EmailMask.mask((String) r[2]), (String) r[3],
                        SqlTimes.instant(r[4])))
                .toList();
        boolean more = rows.size() > limit;
        List<Redemption> page = more ? rows.subList(0, limit) : rows;
        return new CursorPage<>(page, more ? Cursors.encode(page.get(limit - 1).id()) : null);
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "activation_link_not_found", "Không tìm thấy link kích hoạt");
    }

    /** Gọi lại vẫn 200 và giữ thời điểm thu hồi đầu tiên. Quyền đã cấp không bị gỡ. */
    @Transactional
    public Revoked revoke(Long id) {
        if (!links.existsById(id)) {
            throw notFound();
        }
        links.revoke(id, Instant.now(clock));
        var revoked = new Revoked(id, links.findById(id).orElseThrow().getRevokedAt());
        audit.record("LINK_REVOKE", "ACTIVATION_LINK", id, null, revoked);
        return revoked;
    }
}
