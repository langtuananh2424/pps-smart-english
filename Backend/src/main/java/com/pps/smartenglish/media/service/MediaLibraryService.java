package com.pps.smartenglish.media.service;

import com.pps.smartenglish.media.config.MediaProperties;
import com.pps.smartenglish.media.domain.MediaAsset;
import com.pps.smartenglish.media.dto.MediaDtos.LibraryItem;
import com.pps.smartenglish.media.repository.MediaAssetRepository;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.storage.ObjectStorage;
import com.pps.smartenglish.shared.web.CursorPage;
import com.pps.smartenglish.shared.web.Cursors;
import com.pps.smartenglish.shared.web.ListPage;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * PR 7d (bulk-import-spec mục 5): thư viện media dùng chung của CMS. Chỉ liệt kê bản READY, mới nhất trước, phân trang theo số trang hoặc con trỏ
 * như các danh sách CMS khác. q tìm theo tên file gốc (không phân biệt hoa thường) hoặc theo mã M{id}/số id.
 */
@Service
public class MediaLibraryService {

    public static final Set<String> KINDS = Set.of(MediaAsset.IMAGE, MediaAsset.AUDIO, MediaAsset.VIDEO, MediaAsset.YOUTUBE);
    private static final int DEFAULT_LIMIT = 30;
    private static final int MAX_LIMIT = 100;
    private static final int MAX_QUERY = 200;
    private static final Pattern CODE = Pattern.compile("[Mm]?([1-9][0-9]{0,17})");

    private final MediaAssetRepository assets;
    private final ObjectStorage storage;
    private final MediaProperties props;

    MediaLibraryService(MediaAssetRepository assets, ObjectStorage storage, MediaProperties props) {
        this.assets = assets;
        this.storage = storage;
        this.props = props;
    }

    @Transactional(readOnly = true)
    public CursorPage<LibraryItem> list(String kind, String q, String page, String limit, String cursor) {
        var at = ListPage.of(page, limit, cursor, DEFAULT_LIMIT, MAX_LIMIT);
        long before = Cursors.decode(at.cursor());
        Specification<MediaAsset> spec = (root, query, cb) -> cb.and(cb.equal(root.get("status"), MediaAsset.READY),
                cb.lessThan(root.get("id"), before));
        String k = blank(kind);
        if (k != null) {
            String upper = k.toUpperCase(Locale.ROOT);
            if (!KINDS.contains(upper)) {
                throw ApiException.validation("kind", "Chỉ nhận IMAGE, AUDIO, VIDEO hoặc YOUTUBE");
            }
            spec = spec.and((root, query, cb) -> cb.equal(root.get("kind"), upper));
        }
        String text = blank(q);
        if (text != null) {
            if (text.length() > MAX_QUERY) {
                throw ApiException.validation("q", "Từ khóa dài quá " + MAX_QUERY + " ký tự");
            }
            String like = "%" + text.toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            var m = CODE.matcher(text);
            Long id = m.matches() ? Long.valueOf(m.group(1)) : null;
            spec = spec.and((root, query, cb) -> {
                var byName = cb.like(cb.lower(root.get("originalName")), like, '\\');
                return id == null ? byName : cb.or(byName, cb.equal(root.get("id"), id));
            });
        }
        var filter = spec;
        // Slice: không để Spring tự đếm, tổng chỉ đếm khi có số trang
        List<MediaAsset> rows = assets.findBy(filter,
                f -> f.slice(PageRequest.of(at.index(), at.fetch(), Sort.by(Sort.Direction.DESC, "id")))).getContent();
        return at.result(rows, a -> Cursors.encode(a.getId()), () -> assets.count(filter), found -> found.stream().map(this::item).toList());
    }

    /** Video YouTube READY của thư viện theo id (nhập hàng loạt: mã M{id} ở cột Video trỏ tới link YouTube). */
    @Transactional(readOnly = true)
    public Optional<MediaAsset> youtube(long id) {
        return assets.findById(id).filter(a -> a.isReady() && MediaAsset.YOUTUBE.equals(a.getKind()));
    }

    public LibraryItem item(MediaAsset a) {
        String url = a.getStorageKey() == null ? null : storage.presignGet(a.getStorageKey(), props.urlTtl());
        return new LibraryItem(a.getId(), code(a.getId()), a.getKind(), a.getMime(), a.getOriginalName(), a.getSizeBytes(), a.getWidth(),
                a.getHeight(), a.getDurationMs(), a.getYoutubeId(), a.getSourceUrl(), a.getCreatedAt(), url);
    }

    public static String code(long id) {
        return "M" + id;
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
