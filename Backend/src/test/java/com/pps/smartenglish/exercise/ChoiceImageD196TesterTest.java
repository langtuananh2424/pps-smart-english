package com.pps.smartenglish.exercise;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.support.ApiTestBase;
import com.pps.smartenglish.support.FakeStorageConfig.FakeStorage;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Tester D-196 (FR-EX-04 10.12/10.19, FR-ADM-02): lựa chọn chỉ có ảnh từ soạn đến làm bài, phân quyền, thay ảnh giữ lựa chọn. */
class ChoiceImageD196TesterTest extends ApiTestBase {

    private static final String PASSWORD = "Password123!";
    private static final String CMS = "/api/admin/cms";

    @Autowired FakeStorage storage;

    private long insert(String table, Map<String, Object> cols) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(cols.keySet().toArray(String[]::new)).executeAndReturnKey(cols).longValue();
    }

    private Account withRole(String role) throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = ?", u.id(), role);
        return login(u.email(), PASSWORD);
    }

    private Account student() throws Exception {
        return login(register(newEmail(), PASSWORD).email(), PASSWORD);
    }

    private ResultActions call(MockHttpServletRequestBuilder req, Account a, Object body) throws Exception {
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return send(req, a.accessToken());
    }

    private static MockHttpServletRequestBuilder post(String url) {
        return MockMvcRequestBuilders.post(url);
    }

    private JsonNode body(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private long newBank(Account editor) throws Exception {
        long c = insert("courses", Map.of("slug", "ci-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED"));
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "L", "status", "PUBLISHED"));
        long t = insert("topics", Map.of("level_id", lv, "title", "T", "is_free_trial", true, "status", "PUBLISHED"));
        return body(call(post(CMS + "/topics/" + t + "/banks"), editor, Map.of("title", "Bộ", "isTrial", true))
                .andExpect(status().isCreated())).get("id").asLong();
    }

    private long readyImage(Account editor) throws Exception {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(40, 30, BufferedImage.TYPE_INT_RGB), "png", out);
        var permit = body(call(post(CMS + "/media/images"), editor, Map.of("contentType", "image/png")).andExpect(status().isCreated()));
        storage.put(permit.get("fields").get("key").asText(), out.toByteArray());
        long id = permit.get("assetId").asLong();
        call(post(CMS + "/media/" + id + "/complete"), editor, null).andExpect(status().isOk());
        return id;
    }

    private static String img(long id, String alt) {
        return "<img data-asset-id=\"" + id + "\" alt=\"" + alt + "\" data-size=\"SM\" data-pos=\"left\">";
    }

    private Map<String, Object> mcq(String choiceAHtml) {
        return Map.of("type", "CHOICE_ONE", "prompt", "Chọn con mèo", "choices", List.of(
                Map.of("label", "A", "contentHtml", choiceAHtml, "isCorrect", true),
                Map.of("label", "B", "content", "Con chó", "isCorrect", false)));
    }

    @Test
    void learnerSeesSignedImageWithAltAndImageChoiceIsGradedById() throws Exception {
        var editor = withRole("EDITOR");
        long bank = newBank(editor);
        long a = readyImage(editor);
        long q = body(call(post(CMS + "/banks/" + bank + "/questions"), editor, mcq(img(a, "Con mèo"))).andExpect(status().isCreated()))
                .get("id").asLong();
        call(post(CMS + "/banks/" + bank + "/publish"), editor, null).andExpect(status().isOk());

        var learner = student();
        var view = send(get("/api/banks/" + bank), learner.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[0].choices[0].content").value("Con mèo"))
                .andExpect(jsonPath("$.questions[0].choices[0].contentHtml").value(containsString("src=\"http://fake-storage/")))
                .andExpect(jsonPath("$.questions[0].choices[0].contentHtml").value(containsString("alt=\"Con mèo\"")))
                .andExpect(jsonPath("$.questions[0].choices[0].contentHtml").value(containsString("data-size=\"SM\"")))
                .andExpect(jsonPath("$.questions[0].choices[0].contentHtml").value(containsString("data-pos=\"left\"")));
        String raw = view.andReturn().getResponse().getContentAsString();
        assertFalse(raw.contains("isCorrect"));
        JsonNode choices = json.readTree(raw).get("questions").get(0).get("choices");
        long imageChoice = "A".equals(choices.get(0).get("label").asText()) ? choices.get(0).get("id").asLong() : choices.get(1).get("id").asLong();
        long textChoice = "A".equals(choices.get(0).get("label").asText()) ? choices.get(1).get("id").asLong() : choices.get(0).get("id").asLong();

        String attempt = send(post("/api/banks/" + bank + "/attempts").contentType(MediaType.APPLICATION_JSON).content("{}"),
                learner.accessToken()).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = json.readTree(attempt).get("id").asLong();
        var check = (java.util.function.LongFunction<ResultActions>) choice -> {
            try {
                return send(post("/api/attempts/" + id + "/questions/" + q + "/check").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("answer", Map.of("choiceId", choice)))), learner.accessToken());
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        };
        check.apply(textChoice).andExpect(status().isOk()).andExpect(jsonPath("$.correct").value(false));
        check.apply(imageChoice).andExpect(status().isOk()).andExpect(jsonPath("$.correct").value(true));
    }

    @Test
    void replacingTheImageKeepsTheChoiceIdAndAlt() throws Exception {
        var editor = withRole("EDITOR");
        long bank = newBank(editor);
        long first = readyImage(editor);
        long second = readyImage(editor);
        var created = body(call(post(CMS + "/banks/" + bank + "/questions"), editor, mcq(img(first, "Con mèo"))).andExpect(status().isCreated()));
        long q = created.get("id").asLong();
        long choiceA = created.get("choices").get(0).get("id").asLong();

        var updated = body(call(patch(CMS + "/questions/" + q), editor, Map.of("choices", List.of(
                Map.of("label", "A", "contentHtml", img(second, "Con mèo").replace("SM", "LG"), "isCorrect", true),
                Map.of("label", "B", "content", "Con chó", "isCorrect", false)))).andExpect(status().isOk()));
        JsonNode a = updated.get("choices").get(0);
        assertEquals(choiceA, a.get("id").asLong());
        assertTrue(a.get("contentHtml").asText().contains("data-asset-id=\"" + second + "\""), a.toString());
        assertTrue(a.get("contentHtml").asText().contains("data-size=\"LG\""), a.toString());
        assertEquals("Con mèo", a.get("content").asText());
        String stored = jdbc.queryForObject("select content_html from question_choices where id = ?", String.class, choiceA);
        assertFalse(stored.contains("src="), "không lưu URL ký vào DB: " + stored);
    }

    @Test
    void patchWithImageWithoutAltIsRejectedAndNothingChanges() throws Exception {
        var editor = withRole("EDITOR");
        long bank = newBank(editor);
        long first = readyImage(editor);
        var created = body(call(post(CMS + "/banks/" + bank + "/questions"), editor, mcq(img(first, "Con mèo"))).andExpect(status().isCreated()));
        long q = created.get("id").asLong();
        call(patch(CMS + "/questions/" + q), editor, Map.of("choices", List.of(
                Map.of("label", "A", "contentHtml", "<img data-asset-id=\"" + first + "\">", "isCorrect", true),
                Map.of("label", "B", "content", "Con chó", "isCorrect", false)))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.detailCodes[\"choices[0].content\"]").value("question_image_alt"));
        assertTrue(jdbc.queryForObject("select content_html from question_choices where question_id = ? and label = 'A'", String.class, q)
                .contains("alt=\"Con mèo\""));
    }

    @Test
    void learnersAndTeachersCannotUploadOrWriteImageChoices() throws Exception {
        var editor = withRole("EDITOR");
        long bank = newBank(editor);
        long a = readyImage(editor);
        for (var who : List.of(student(), withRole("ASSISTANT"))) {
            call(post(CMS + "/media/images"), who, Map.of("contentType", "image/webp")).andExpect(status().isForbidden());
            call(post(CMS + "/banks/" + bank + "/questions"), who, mcq(img(a, "x"))).andExpect(status().isForbidden());
        }
        mvc.perform(post(CMS + "/media/images").contentType(MediaType.APPLICATION_JSON).content("{\"contentType\":\"image/webp\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void webpPermitWithNonImageBytesFailsOnComplete() throws Exception {
        var editor = withRole("EDITOR");
        var permit = body(call(post(CMS + "/media/images"), editor, Map.of("contentType", "image/webp")).andExpect(status().isCreated()));
        storage.put(permit.get("fields").get("key").asText(), "RIFF\0\0\0\0WEBPVP8 <script>alert(1)</script>".getBytes());
        call(post(CMS + "/media/" + permit.get("assetId").asLong() + "/complete"), editor, null)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("image_invalid"));
        jdbc.update("delete from media_assets where id = ?", permit.get("assetId").asLong()); // không để lại lượt tải dở cho test dọn media
    }

    @Test
    void unknownSizeAndPositionInPromptAreDroppedToo() throws Exception {
        var editor = withRole("EDITOR");
        long bank = newBank(editor);
        long a = readyImage(editor);
        var q = body(call(post(CMS + "/banks/" + bank + "/questions"), editor, Map.of("type", "CHOICE_ONE",
                "promptHtml", "<p>Q<img data-asset-id=\"" + a + "\" alt=\"x\" data-size=\"XL\" data-pos=\"javascript:1\" onload=\"x()\"></p>",
                "choices", List.of(Map.of("label", "A", "content", "1", "isCorrect", true), Map.of("label", "B", "content", "2", "isCorrect", false))))
                .andExpect(status().isCreated()));
        String stored = jdbc.queryForObject("select prompt_html from questions where id = ?", String.class, q.get("id").asLong());
        assertEquals("<p>Q<img data-asset-id=\"" + a + "\" alt=\"x\"></p>", stored);
    }

    private JsonNode patchChoiceA(Account editor, long q, String htmlA, boolean aCorrect) throws Exception {
        return body(call(patch(CMS + "/questions/" + q), editor, Map.of("choices", List.of(
                Map.of("label", "A", "contentHtml", htmlA, "isCorrect", aCorrect),
                Map.of("label", "B", "content", "Con chó", "isCorrect", !aCorrect)))).andExpect(status().isOk()));
    }

    /** Quyết định Opus: chỉ đổi cỡ/vị trí thì lưu nhưng không tăng answerVersion; thay ảnh, đổi alt, chữ, đáp án thì tăng. */
    @Test
    void onlyDisplayChangesKeepTheAnswerVersion() throws Exception {
        var editor = withRole("EDITOR");
        long bank = newBank(editor);
        long first = readyImage(editor);
        long second = readyImage(editor);
        String base = "<img data-asset-id=\"" + first + "\" alt=\"Con mèo\" data-size=\"MD\" data-pos=\"center\">";
        var created = body(call(post(CMS + "/banks/" + bank + "/questions"), editor, mcq(base)).andExpect(status().isCreated()));
        long q = created.get("id").asLong();
        int v = created.get("answerVersion").asInt();

        var display = patchChoiceA(editor, q, base.replace("\"MD\"", "\"LG\"").replace("\"center\"", "\"top\""), true);
        assertEquals(v, display.get("answerVersion").asInt(), "đổi cỡ/vị trí không được tăng phiên bản");
        assertTrue(display.get("choices").get(0).get("contentHtml").asText().contains("data-size=\"LG\""), "đổi cỡ vẫn phải được lưu");
        assertTrue(display.get("choices").get(0).get("contentHtml").asText().contains("data-pos=\"top\""));
        String shown = "<img data-asset-id=\"" + first + "\" alt=\"Con mèo\" data-size=\"LG\" data-pos=\"top\">";

        // bỏ hẳn cỡ/vị trí (về mặc định) cũng là đổi hiển thị
        assertEquals(v, patchChoiceA(editor, q, "<img data-asset-id=\"" + first + "\" alt=\"Con mèo\">", true).get("answerVersion").asInt());
        assertEquals(v, patchChoiceA(editor, q, shown, true).get("answerVersion").asInt());

        int alt = patchChoiceA(editor, q, shown.replace("Con mèo", "Mèo đen"), true).get("answerVersion").asInt();
        assertEquals(v + 1, alt, "đổi mô tả phải tăng phiên bản");
        String altHtml = shown.replace("Con mèo", "Mèo đen");
        int img = patchChoiceA(editor, q, altHtml.replace("\"" + first + "\"", "\"" + second + "\""), true).get("answerVersion").asInt();
        assertEquals(alt + 1, img, "thay ảnh phải tăng phiên bản");
        String imgHtml = altHtml.replace("\"" + first + "\"", "\"" + second + "\"");
        int text = patchChoiceA(editor, q, "<p>Cat</p>" + imgHtml, true).get("answerVersion").asInt();
        assertEquals(img + 1, text, "thêm chữ phải tăng phiên bản");
        int correct = patchChoiceA(editor, q, "<p>Cat</p>" + imgHtml, false).get("answerVersion").asInt();
        assertEquals(text + 1, correct, "đổi đáp án đúng phải tăng phiên bản");
        // gửi lại y nguyên: không đổi gì
        assertEquals(correct, patchChoiceA(editor, q, "<p>Cat</p>" + imgHtml, false).get("answerVersion").asInt());
    }
}
