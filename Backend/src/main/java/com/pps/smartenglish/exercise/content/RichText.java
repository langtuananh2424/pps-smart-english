package com.pps.smartenglish.exercise.content;

import com.pps.smartenglish.media.dto.MediaDtos.MediaFile;
import com.pps.smartenglish.media.service.MediaService;
import com.pps.smartenglish.shared.error.ApiException;
import java.time.Duration;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.jsoup.safety.Safelist;
import org.springframework.stereotype.Component;

/**
 * D-133: HTML từ TipTap luôn được server làm sạch trước khi lưu; ảnh chỉ mang data-asset-id, URL ký sinh lúc đọc.
 * Danh sách thẻ là hợp đồng với trình soạn trên web: thêm thẻ ở đây thì phải thêm ở extension TipTap.
 */
@Component
public class RichText {

    /** html đã sạch; text suy ra để lưu ở cột chữ thường; assetIds theo thứ tự xuất hiện, không trùng. */
    public record Sanitized(String html, String text, List<Long> assetIds) {}

    private static final Safelist SAFELIST = Safelist.none()
            .addTags("p", "br", "strong", "b", "em", "i", "u", "s", "sub", "sup", "ul", "ol", "li", "blockquote", "h3", "h4",
                    "table", "thead", "tbody", "tr", "th", "td", "img")
            .addAttributes("th", "colspan", "rowspan").addAttributes("td", "colspan", "rowspan")
            .addAttributes("img", "data-asset-id", "alt", "data-size", "data-pos");

    /** D-196: ảnh lựa chọn; các thuộc tính này dùng chung policy ảnh nên câu hỏi/đề bài cũng giữ được (không hại, giá trị đã lọc). */
    private static final Set<String> SIZES = Set.of("SM", "MD", "LG");
    private static final Set<String> POSITIONS = Set.of("center", "top", "bottom", "left", "right");
    public static final int ALT_MAX = 250;

    private static final Document.OutputSettings COMPACT = new Document.OutputSettings().prettyPrint(false);

    private final MediaService media;

    RichText(MediaService media) {
        this.media = media;
    }

    public Sanitized sanitize(String html) {
        Document doc = Jsoup.parseBodyFragment(Jsoup.clean(html, "", SAFELIST, COMPACT));
        Set<Long> ids = new LinkedHashSet<>();
        for (Element img : doc.body().select("img")) {
            Long id = assetId(img);
            if (id == null) {
                img.remove();
            } else {
                ids.add(id);
                cleanImageAttrs(img);
            }
        }
        doc.outputSettings(COMPACT);
        return new Sanitized(doc.body().html(), doc.body().text().strip(), List.copyOf(ids));
    }

    /**
     * Sanitize rồi bắt buộc có chữ: cột chữ thường không được trống và không vượt maxChars (giới hạn của cột đó).
     * field là đường dẫn lỗi trả về cho người soạn.
     */
    public Sanitized sanitizeRequiringText(String field, String html, int maxChars) {
        Sanitized s = sanitize(html);
        if (s.text().isEmpty()) {
            throw ApiException.invalid(field, "not_blank");
        }
        if (s.text().length() > maxChars) {
            throw ApiException.invalid(field, "question_rich_too_long", maxChars);
        }
        return s;
    }

    /**
     * D-196: lựa chọn hợp lệ khi có chữ hoặc ít nhất một ảnh; mọi ảnh phải có mô tả (alt), tối đa maxImages ảnh.
     * Lựa chọn chỉ có ảnh thì chữ thuần lấy từ alt để cột content (NOT NULL) và người chấm vẫn có nội dung.
     */
    public Sanitized sanitizeChoice(String field, String html, int maxChars, int maxImages) {
        Sanitized s = sanitize(html);
        Elements imgs = Jsoup.parseBodyFragment(s.html()).body().select("img");
        if (s.text().isEmpty() && imgs.isEmpty()) {
            throw ApiException.invalid(field, "not_blank");
        }
        if (s.text().length() > maxChars) {
            throw ApiException.invalid(field, "question_rich_too_long", maxChars);
        }
        if (imgs.size() > maxImages) {
            throw ApiException.invalid(field, "question_images_max", maxImages);
        }
        if (imgs.stream().anyMatch(i -> i.attr("alt").isBlank())) {
            throw ApiException.invalid(field, "question_image_alt");
        }
        String text = s.text().isEmpty() ? imgs.stream().map(i -> i.attr("alt")).collect(Collectors.joining(" ")) : s.text();
        return new Sanitized(s.html(), text, s.assetIds());
    }

    /** Alt gọn lại; size/pos ngoài danh sách thì bỏ (về mặc định) thay vì báo lỗi, như cách bỏ ảnh sai id. */
    private static void cleanImageAttrs(Element img) {
        String alt = img.attr("alt").strip();
        if (alt.isEmpty()) {
            img.removeAttr("alt");
        } else {
            // Cắt theo code point để không tách cặp surrogate (emoji).
            img.attr("alt", alt.codePointCount(0, alt.length()) > ALT_MAX ? alt.substring(0, alt.offsetByCodePoints(0, ALT_MAX)) : alt);
        }
        if (!SIZES.contains(img.attr("data-size"))) {
            img.removeAttr("data-size");
        }
        if (!POSITIONS.contains(img.attr("data-pos"))) {
            img.removeAttr("data-pos");
        }
    }

    /** HTML bỏ data-size/data-pos của ảnh: dùng để so "đổi nội dung chấm" khỏi tính đổi thuần hiển thị (D-196). */
    public static String withoutDisplayAttrs(String html) {
        if (html == null) {
            return null;
        }
        Document d = Jsoup.parseBodyFragment(html);
        d.select("img").forEach(i -> i.removeAttr("data-size").removeAttr("data-pos"));
        return d.body().html();
    }

    /** Mọi ảnh trong HTML phải là ảnh READY (400 media_not_ready). Một lần gọi cho cả request. */
    public void requireReady(Collection<Long> assetIds) {
        if (!assetIds.isEmpty()) {
            media.requireImages(assetIds);
        }
    }

    /**
     * Dựng HTML để trả ra: thêm src ký sẵn, width, height cho từng ảnh; ảnh chưa READY thì bỏ. Một lần gọi MediaService cho
     * toàn bộ chuỗi đưa vào. Khóa kết quả là chính chuỗi đã lưu; null và chuỗi trống bị bỏ qua.
     */
    public Map<String, String> render(Collection<String> stored) {
        return render(stored, media::files);
    }

    public Map<String, String> render(Collection<String> stored, Duration linkTtl) {
        return render(stored, ids -> media.files(ids, linkTtl));
    }

    private Map<String, String> render(Collection<String> stored, Function<Set<Long>, Map<Long, MediaFile>> signFiles) {
        Map<String, Document> docs = new HashMap<>();
        Set<Long> ids = new LinkedHashSet<>();
        for (String html : stored) {
            if (html != null && !html.isBlank() && !docs.containsKey(html)) {
                Document d = Jsoup.parseBodyFragment(html);
                d.outputSettings(COMPACT);
                d.body().select("img").forEach(i -> {
                    Long id = assetId(i);
                    if (id != null) {
                        ids.add(id);
                    }
                });
                docs.put(html, d);
            }
        }
        Map<Long, MediaFile> files = ids.isEmpty() ? Map.of() : signFiles.apply(ids);
        Map<String, String> out = new HashMap<>();
        docs.forEach((html, d) -> {
            for (Element img : d.body().select("img")) {
                Long id = assetId(img);
                MediaFile f = id == null ? null : files.get(id);
                if (f == null) {
                    img.remove();
                } else {
                    img.attr("src", f.url()).attr("width", String.valueOf(f.width())).attr("height", String.valueOf(f.height()));
                }
            }
            out.put(html, d.body().html());
        });
        return out;
    }

    private static Long assetId(Element img) {
        String raw = img.attr("data-asset-id");
        if (!raw.matches("[0-9]{1,18}")) {
            return null;
        }
        long id = Long.parseLong(raw);
        return id > 0 ? id : null;
    }
}
