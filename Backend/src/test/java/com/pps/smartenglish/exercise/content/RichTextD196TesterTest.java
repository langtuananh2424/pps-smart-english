package com.pps.smartenglish.exercise.content;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pps.smartenglish.media.dto.MediaDtos.MediaFile;
import com.pps.smartenglish.media.service.MediaService;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Attribute;
import org.jsoup.nodes.Element;
import org.junit.jupiter.api.Test;

/** Tester D-196: alt/data-size/data-pos không mở đường XSS, sanitizeChoice đúng nghiệp vụ ở biên. */
class RichTextD196TesterTest {

    private static final Set<String> IMG_ATTRS = Set.of("data-asset-id", "alt", "data-size", "data-pos");

    private final MediaService media = mock(MediaService.class);
    private final RichText rich = new RichText(media);

    /** Trình duyệt phân tích lại HTML đã lưu: không phần tử nào có thuộc tính ngoài danh sách, không script/svg/style. */
    private static void assertInert(String html) {
        for (Element e : Jsoup.parseBodyFragment(html).body().getAllElements()) {
            assertFalse(Set.of("script", "svg", "math", "style", "iframe", "a", "noscript", "template").contains(e.normalName()), html);
            for (Attribute a : e.attributes()) {
                assertFalse(a.getKey().toLowerCase().startsWith("on"), html);
                if (e.normalName().equals("img")) {
                    assertTrue(IMG_ATTRS.contains(a.getKey()), "thuộc tính lạ " + a.getKey() + " trong " + html);
                }
            }
        }
    }

    @Test
    void quoteBreakoutInAltDoesNotCreateHandlers() {
        String[] payloads = {
            "<img data-asset-id=\"1\" alt='x\" onerror=\"alert(1)'>",
            "<img data-asset-id=\"1\" alt=\"x' onerror='alert(1)\">",
            "<img data-asset-id=\"1\" alt=x onerror=alert(1) data-size=SM>",
            "<img data-asset-id=\"1\" alt=\"`onerror=alert(1)\" data-pos=\"left\" ONERROR=\"alert(1)\">",
            "<img data-asset-id=\"1\" alt=\"javascript:alert(1)\" data-size=\"javascript:alert(1)\" data-pos=\"expression(alert(1))\">",
        };
        for (String p : payloads) {
            var out = rich.sanitize(p);
            assertInert(out.html());
            assertInert(rich.sanitize(out.html()).html());
        }
        // giá trị lạ của size/pos bị bỏ, alt chỉ là chữ
        var js = rich.sanitize(payloads[4]).html();
        assertEquals("<img data-asset-id=\"1\" alt=\"javascript:alert(1)\">", js);
    }

    @Test
    void htmlInsideAltStaysEscapedAfterSanitizeAndRender() {
        when(media.files(anyCollection())).thenReturn(Map.of(1L, new MediaFile(1L, "http://s/1.webp", 4, 3)));
        String mxss = "<img data-asset-id=\"1\" alt=\"</p><script>alert(1)</script><img src=x onerror=alert(1)>\">"
                + "<svg><p><style><img data-asset-id=\"1\" alt=\"</style><img src onerror=alert(1)>\"></style></p></svg>"
                + "<noscript><p title=\"</noscript><img src=x onerror=alert(1)>\"></noscript>";
        var once = rich.sanitize(mxss);
        assertInert(once.html());
        var rendered = rich.render(List.of(once.html())).get(once.html());
        // sau render có thêm src/width/height do server ký; vẫn không handler, không thẻ nguy hiểm
        for (Element e : Jsoup.parseBodyFragment(rendered).body().getAllElements()) {
            e.attributes().forEach(a -> assertFalse(a.getKey().toLowerCase().startsWith("on"), rendered));
            assertFalse(Set.of("script", "svg", "style", "noscript").contains(e.normalName()), rendered);
        }
        assertEquals(once.html(), rich.sanitize(once.html()).html());
    }

    @Test
    void sizeAndPositionAreExactCaseSensitiveValues() {
        assertEquals("<img data-asset-id=\"1\">", rich.sanitize("<img data-asset-id=\"1\" data-size=\"sm\" data-pos=\"CENTER\">").html());
        assertEquals("<img data-asset-id=\"1\">", rich.sanitize("<img data-asset-id=\"1\" data-size=\" SM\" data-pos=\"left \">").html());
        assertEquals("<img data-asset-id=\"1\" data-size=\"LG\" data-pos=\"bottom\">",
                rich.sanitize("<img data-asset-id=\"1\" data-size=\"LG\" data-pos=\"bottom\">").html());
    }

    @Test
    void altControlCharactersNeverReachTheDatabase() {
        // PostgreSQL không lưu được U+0000 trong text; trình phân tích HTML phải thay nó trước khi lưu
        var out = rich.sanitizeChoice("f", "<img data-asset-id=\"1\" alt=\"a\u0000b\">", 500, 1);
        assertFalse(out.html().contains("\u0000"), out.html());
        assertFalse(out.text().contains("\u0000"), out.text());
    }

    @Test
    void altCutAt250KeepsWholeCharacters() {
        // 249 ký tự + emoji (2 code unit): cắt ở 250 code unit làm vỡ cặp surrogate
        String alt = "a".repeat(249) + "😀";
        var out = rich.sanitizeChoice("f", "<img data-asset-id=\"1\" alt=\"" + alt + "\">", 500, 1);
        String kept = Jsoup.parseBodyFragment(out.html()).selectFirst("img").attr("alt");
        assertFalse(hasLoneSurrogate(kept), "alt chứa nửa cặp surrogate");
        assertFalse(hasLoneSurrogate(out.text()), "content chứa nửa cặp surrogate");
        assertFalse(out.html().toLowerCase().contains("&#xd83d;"), out.html());
    }

    private static boolean hasLoneSurrogate(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isHighSurrogate(c) && (i + 1 >= s.length() || !Character.isLowSurrogate(s.charAt(i + 1)))) {
                return true;
            }
            if (Character.isLowSurrogate(c) && (i == 0 || !Character.isHighSurrogate(s.charAt(i - 1)))) {
                return true;
            }
        }
        return false;
    }

    @Test
    void choiceWithTextAndImageKeepsTextAsContentAndNeedsAlt() {
        var both = rich.sanitizeChoice("f", "<p>Cat <img data-asset-id=\"3\" alt=\"Con mèo\" data-size=\"SM\"></p>", 500, 1);
        assertEquals("Cat", both.text());
        assertEquals(List.of(3L), both.assetIds());
        var noAlt = assertThrows(ApiException.class, () -> rich.sanitizeChoice("f", "<p>Cat <img data-asset-id=\"3\"></p>", 500, 1));
        assertEquals("question_image_alt", noAlt.getFields().get("f").code());
    }

    @Test
    void imageWithBadIdIsDroppedSoTheChoiceIsEmpty() {
        var e = assertThrows(ApiException.class, () -> rich.sanitizeChoice("f", "<img data-asset-id=\"abc\" alt=\"x\">", 500, 1));
        assertEquals("not_blank", e.getFields().get("f").code());
        // ảnh không có data-asset-id (src ngoài) không được tính là ảnh
        assertThrows(ApiException.class, () -> rich.sanitizeChoice("f", "<img src=\"http://evil/x.png\" alt=\"x\">", 500, 1));
    }

    @Test
    void nbspOnlyChoiceIsEmpty() {
        var e = assertThrows(ApiException.class, () -> rich.sanitizeChoice("f", "<p>&nbsp;</p>", 500, 1));
        assertEquals("not_blank", e.getFields().get("f").code());
    }

    @Test
    void sameAssetTwiceStillCountsAsTwoImages() {
        assertThrows(ApiException.class, () -> rich.sanitizeChoice("f",
                "<img data-asset-id=\"1\" alt=\"a\"><img data-asset-id=\"1\" alt=\"a\">", 500, 1));
    }

    @Test
    void textOverLimitIsRejected() {
        var e = assertThrows(ApiException.class, () -> rich.sanitizeChoice("f", "<p>" + "x".repeat(11) + "</p>", 10, 1));
        assertEquals("question_rich_too_long", e.getFields().get("f").code());
        assertEquals(10, e.getFields().get("f").args()[0]);
    }
}
