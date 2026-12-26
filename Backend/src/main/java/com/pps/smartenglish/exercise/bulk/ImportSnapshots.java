package com.pps.smartenglish.exercise.bulk;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pps.smartenglish.exercise.bulk.PlanModel.Stored;
import com.pps.smartenglish.exercise.domain.Question;
import com.pps.smartenglish.exercise.domain.QuestionChoice;
import com.pps.smartenglish.exercise.domain.QuestionGroup;
import com.pps.smartenglish.exercise.domain.QuestionTag;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.exercise.dto.QuestionMediaDtos.MediaInput;
import com.pps.smartenglish.exercise.repository.QuestionChoiceRepository;
import com.pps.smartenglish.exercise.repository.QuestionGroupRepository;
import com.pps.smartenglish.exercise.repository.QuestionTagRepository;
import com.pps.smartenglish.exercise.service.CmsGroupService.Prepared;
import com.pps.smartenglish.exercise.service.QuestionMediaService;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Ảnh chụp bản trước lô của câu/nhóm được cập nhật (import_batch_snapshots) để hoàn tác khôi phục đúng (D-205): nội dung, lựa chọn,
 * payload, đáp án, thẻ, media, answer_version. Ghi bằng JDBC vì khóa chính ghép (batch, loại, id) không hợp với JPA.
 */
@Component
class ImportSnapshots {

    static final String QUESTION = "QUESTION";
    static final String GROUP = "GROUP";

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final QuestionChoiceRepository choices;
    private final QuestionTagRepository tags;
    private final QuestionMediaService media;
    private final QuestionGroupRepository groups;

    ImportSnapshots(JdbcTemplate jdbc, ObjectMapper json, QuestionChoiceRepository choices, QuestionTagRepository tags,
                    QuestionMediaService media, QuestionGroupRepository groups) {
        this.jdbc = jdbc;
        this.json = json;
        this.choices = choices;
        this.tags = tags;
        this.media = media;
        this.groups = groups;
    }

    void saveQuestion(long batchId, Stored s) {
        Question q = s.question();
        ObjectNode n = json.createObjectNode();
        n.put("type", q.getType().name());
        n.put("variant", q.getVariant());
        n.set("topicTags", json.valueToTree(q.getTopicTags()));
        n.put("prompt", q.getPrompt());
        n.put("promptHtml", q.getPromptHtml());
        if (q.getGroupId() != null) {
            n.put("groupId", q.getGroupId());
        }
        n.put("instruction", q.getInstruction());
        n.put("transcriptExcerpt", q.getTranscriptExcerpt());
        n.set("payload", q.getPayload());
        n.set("answerKey", q.getAnswerKey());
        n.put("explanation", q.getExplanation());
        n.put("sortOrder", q.getSortOrder());
        n.put("skill", q.getSkill());
        n.put("answerVersion", q.getAnswerVersion());
        n.put("externalKey", q.getExternalKey());
        n.put("archived", q.getArchivedAt() != null);
        ArrayNode ch = n.putArray("choices");
        for (QuestionChoice c : s.choices()) {
            ch.addObject().put("label", c.getLabel()).put("content", c.getContent()).put("contentHtml", c.getContentHtml())
                    .put("correct", c.isCorrect()).put("explanation", c.getExplanation());
        }
        n.set("tagIds", json.valueToTree(s.tagIds()));
        n.set("media", json.valueToTree(s.media()));
        save(batchId, QUESTION, q.getId(), n);
    }

    void saveGroup(long batchId, QuestionGroup g) {
        ObjectNode n = json.valueToTree(Prepared.of(g));
        if (g.getPartId() != null) {
            n.put("partId", g.getPartId());
        }
        save(batchId, GROUP, g.getId(), n);
    }

    private void save(long batchId, String entity, long id, JsonNode before) {
        jdbc.update("insert into import_batch_snapshots (batch_id, entity, entity_id, before) values (?, ?, ?, cast(? as jsonb))", batchId,
                entity, id, before.toString());
    }

    /** id -> ảnh chụp của một loại, theo thứ tự id. */
    Map<Long, JsonNode> load(long batchId, String entity) {
        Map<Long, JsonNode> out = new LinkedHashMap<>();
        jdbc.query("select entity_id, before::text as before from import_batch_snapshots where batch_id = ? and entity = ? order by entity_id",
                rs -> {
                    try {
                        out.put(rs.getLong("entity_id"), json.readTree(rs.getString("before")));
                    } catch (java.io.IOException e) {
                        throw new java.io.UncheckedIOException(e);
                    }
                }, batchId, entity);
        return out;
    }

    /** Đưa câu về đúng bản chụp; người gọi chỉ gọi với câu chưa có lượt làm nên xóa-ghi lại lựa chọn và thẻ là an toàn. */
    void restoreQuestion(Question q, JsonNode s) {
        q.setType(QuestionType.valueOf(s.path("type").asText()));
        q.setVariant(text(s, "variant"));
        q.setTopicTags(json.convertValue(s.path("topicTags"), new com.fasterxml.jackson.core.type.TypeReference<List<String>>() {}));
        q.setPrompt(text(s, "prompt"));
        q.setPromptHtml(text(s, "promptHtml"));
        Long groupId = longOf(s, "groupId");
        q.setGroupId(groupId != null && groups.existsById(groupId) ? groupId : null); // nhóm cũ có thể đã bị xóa trong CMS sau lô
        q.setInstruction(text(s, "instruction"));
        q.setTranscriptExcerpt(text(s, "transcriptExcerpt"));
        q.setPayload(s.hasNonNull("payload") ? s.get("payload") : null);
        q.setAnswerKey(s.hasNonNull("answerKey") ? s.get("answerKey") : null);
        q.setExplanation(text(s, "explanation"));
        q.setSortOrder(s.path("sortOrder").asInt());
        q.setSkill(text(s, "skill"));
        q.restoreAnswerVersion(s.path("answerVersion").asInt(1));
        q.setExternalKey(text(s, "externalKey"));
        long id = q.getId();
        choices.deleteByQuestionId(id);
        tags.deleteByQuestionId(id);
        choices.flush();
        List<QuestionChoice> cs = new ArrayList<>();
        s.path("choices").forEach(c -> cs.add(new QuestionChoice(id, c.path("label").asText(), text(c, "content"), text(c, "contentHtml"),
                c.path("correct").asBoolean(), text(c, "explanation"))));
        choices.saveAll(cs);
        List<QuestionTag> ts = new ArrayList<>();
        s.path("tagIds").forEach(t -> ts.add(new QuestionTag(id, t.asLong())));
        tags.saveAll(ts);
        List<MediaInput> ms = new ArrayList<>();
        s.path("media").forEach(m -> ms.add(new MediaInput(m.path("assetId").asLong(), m.path("role").asText(), m.path("displaySize").asText(),
                m.path("altText").asText())));
        media.set(id, ms);
    }

    void restoreGroup(QuestionGroup g, JsonNode s, boolean partExists) {
        new Prepared(text(s, "title"), text(s, "instruction"), text(s, "passageHtml"), longOf(s, "audioAssetId"), text(s, "transcriptHtml"),
                longOf(s, "videoAssetId"), text(s, "videoYoutubeId"), s.hasNonNull("videoDurationSec") ? s.get("videoDurationSec").asInt() : null,
                s.hasNonNull("layout") ? s.get("layout") : null, s.hasNonNull("playLimit") ? s.get("playLimit").asInt() : null,
                s.path("sortOrder").asInt()).fill(g);
        g.setPartId(partExists ? longOf(s, "partId") : null);
    }

    static Long longOf(JsonNode s, String f) {
        return s.hasNonNull(f) ? s.get(f).asLong() : null;
    }

    private static String text(JsonNode s, String f) {
        return s.hasNonNull(f) ? s.get(f).asText() : null;
    }
}
