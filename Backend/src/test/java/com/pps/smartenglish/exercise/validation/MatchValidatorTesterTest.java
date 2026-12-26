package com.pps.smartenglish.exercise.validation;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Tester D-202: MatchValidator Cách A/B, biến thể, display, reuse và dữ liệu do V71 sinh ra phải còn sửa được. */
class MatchValidatorTesterTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final MatchValidator match = new MatchValidator();

    private static JsonNode j(String s) {
        try {
            return s == null ? null : JSON.readTree(s);
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    private static QuestionDraft d(String payload, String key, String variant) {
        return new QuestionDraft(j(payload), j(key), List.of(), variant, List.of());
    }

    private void ok(String payload, String key, String variant) {
        assertDoesNotThrow(() -> match.validate(d(payload, key, variant), Set.of()));
    }

    private String bad(String payload, String key, String variant) {
        return assertThrows(ApiException.class, () -> match.validate(d(payload, key, variant), Set.of())).getMessage();
    }

    private static final String A = "{\"items\":[{\"id\":\"i1\",\"text\":\"x\"},{\"id\":\"i2\",\"text\":\"y\"}],"
            + "\"options\":[{\"id\":\"A\",\"text\":\"a\"},{\"id\":\"B\",\"text\":\"b\"}]%s}";
    private static final String A_KEY = "{\"matches\":{\"i1\":\"A\",\"i2\":\"B\"}}";

    @Test
    void wayAOptionalFieldsAreStrict() {
        ok(A.formatted(""), A_KEY, null);
        ok(A.formatted(",\"display\":\"LINES\",\"reuse\":true,\"scoring\":\"ALL\""), A_KEY, null);
        bad(A.formatted(",\"display\":\"lines\""), A_KEY, null); // đúng chữ hoa như enum
        bad(A.formatted(",\"display\":null"), A_KEY, null);
        bad(A.formatted(",\"display\":1"), A_KEY, null);
        bad(A.formatted(",\"display\":\"LIST\""), A_KEY, null); // LIST/GRID là của bố cục nhóm, không phải của Cách A
        bad(A.formatted(",\"reuse\":\"true\""), A_KEY, null);
        bad(A.formatted(",\"reuse\":1"), A_KEY, null);
        bad(A.formatted(",\"reuse\":null"), A_KEY, null);
        bad(A.formatted(",\"allowReuse\":true"), A_KEY, null); // tên cũ của web không được lưu
        bad(A.formatted(",\"scoring\":\"all\""), A_KEY, null);
    }

    @Test
    void wayAKeyMustCoverEveryItemWithAKnownOption() {
        bad(A.formatted(""), "{\"matches\":{\"i1\":\"A\"}}", null); // thiếu mục
        bad(A.formatted(""), "{\"matches\":{\"i1\":\"A\",\"i2\":\"C\"}}", null); // lựa chọn không tồn tại
        bad(A.formatted(""), "{\"matches\":{\"i1\":\"A\",\"i2\":\"b\"}}", null); // id so nguyên văn
        bad(A.formatted(""), "{\"matches\":{\"i1\":\"A\",\"i2\":\"B\",\"i3\":\"A\"}}", null); // mục lạ
        bad(A.formatted(""), "{\"matches\":{\"i1\":\"A\",\"i2\":[\"B\"]}}", null);
        bad(A.formatted(""), "{\"matches\":[\"A\",\"B\"]}", null);
        bad(A.formatted(""), "{\"pairs\":{\"i1\":\"A\",\"i2\":\"B\"}}", null); // dạng cũ CONNECTIVE_MATCH
        bad("{\"options\":[{\"id\":\"A\",\"text\":\"a\"},{\"id\":\"B\",\"text\":\"b\"}]}", "{\"matches\":{}}", null); // thiếu items
        bad("{\"items\":[{\"id\":\"i1\",\"text\":\"x\"}]}", "{\"matches\":{\"i1\":\"A\"}}", null); // thiếu options
        bad("{\"left\":[{\"id\":\"l1\",\"text\":\"x\"}],\"right\":[{\"id\":\"r1\",\"text\":\"y\"}]}", "{\"pairs\":{\"l1\":\"r1\"}}", null);
    }

    @Test
    void wayAHasNoVariant() {
        for (String v : List.of("MATCH_INFO", "MATCH_HEADINGS", "MATCH_FEATURES", "MATCH_ENDINGS", "MATCHING", "MAP")) {
            bad(A.formatted(""), A_KEY, v);
        }
        bad(A.formatted(""), A_KEY, "TFNG"); // biến thể của dạng khác
        bad(A.formatted(""), A_KEY, "match_info");
    }

    @Test
    void wayBNeedsNonBlankItemAndOptionOnly() {
        ok("{\"item\":\"Paragraph B\"}", "{\"option\":\"ii\"}", "MATCH_HEADINGS");
        ok("{\"item\":\"Paragraph B\"}", "{\"option\":\"ii\"}", null); // ghép đáp án chung (10.14, 10.15)
        bad("{\"item\":\"\"}", "{\"option\":\"ii\"}", "MATCH_INFO");
        bad("{\"item\":\"   \"}", "{\"option\":\"ii\"}", "MATCH_INFO");
        bad("{\"item\":5}", "{\"option\":\"ii\"}", "MATCH_INFO");
        bad("{\"item\":\"" + "x".repeat(JsonRules.TEXT_MAX + 1) + "\"}", "{\"option\":\"ii\"}", "MATCH_INFO");
        bad("{\"item\":\"x\",\"display\":\"GRID\"}", "{\"option\":\"ii\"}", null); // display chỉ của Cách A
        bad("{\"item\":\"x\",\"reuse\":true}", "{\"option\":\"ii\"}", null);
        bad("{\"item\":\"x\",\"scoring\":\"ALL\"}", "{\"option\":\"ii\"}", null);
        bad("{\"item\":\"x\",\"items\":[]}", "{\"option\":\"ii\"}", null);
        bad("{\"item\":\"x\"}", "{\"value\":\"ii\"}", "MATCH_INFO"); // key dạng câu trả lời
        bad("{\"item\":\"x\"}", "{\"option\":\"\"}", "MATCH_INFO");
        bad("{\"item\":\"x\"}", "{\"option\":1}", "MATCH_INFO");
        bad("{\"item\":\"x\"}", null, "MATCH_INFO");
        bad("{\"item\":\"x\"}", "{\"option\":\"ii\"}", "UNKNOWN");
        bad("{\"statement\":\"x\"}", "{\"option\":\"ii\"}", "MATCH_INFO"); // trường IELTS cũ không còn nhận
    }

    @Test
    void listSizesAreBounded() {
        StringBuilder items = new StringBuilder();
        StringBuilder key = new StringBuilder();
        for (int i = 0; i <= JsonRules.LIST_MAX; i++) {
            items.append(i == 0 ? "" : ",").append("{\"id\":\"i").append(i).append("\",\"text\":\"t\"}");
            key.append(i == 0 ? "" : ",").append("\"i").append(i).append("\":\"A\"");
        }
        bad("{\"items\":[" + items + "],\"options\":[{\"id\":\"A\",\"text\":\"a\"},{\"id\":\"B\",\"text\":\"b\"}]}", "{\"matches\":{" + key + "}}", null);
    }

    /**
     * CONNECTIVE_MATCH cũ chỉ cần 1 vế phải (MatchValidator cũ: idTextList(right, min 1)). V71 đổi right thành options nguyên vẹn,
     * nên câu cũ 1 vế phải sau migration phải vẫn lưu được khi CMS sửa (vd sửa đề). Hiện MatchValidator đòi options tối thiểu 2.
     */
    @Test
    void migratedConnectiveMatchWithOneRightSideStaysEditable() {
        ok("{\"items\":[{\"id\":\"l1\",\"text\":\"It rained\"}],\"options\":[{\"id\":\"r1\",\"text\":\"so we stayed in\"}],"
                + "\"scoring\":\"ALL\",\"display\":\"LINES\"}", "{\"matches\":{\"l1\":\"r1\"}}", null);
    }
}
