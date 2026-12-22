package com.pps.smartenglish.exercise.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.exercise.domain.LayoutKind;
import com.pps.smartenglish.exercise.domain.Question;
import com.pps.smartenglish.exercise.domain.QuestionGroup;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.exercise.repository.QuestionGroupRepository;
import com.pps.smartenglish.exercise.repository.QuestionRepository;
import com.pps.smartenglish.exercise.validation.LayoutIndex;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.media.service.VideoMediaService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * D-154, D-157: kiểm chéo câu và layout của nhóm. Câu dạng layout phải thuộc nhóm có layout cùng kind; slot phải có trong layout và
 * mỗi slot đúng một câu; option của đáp án phải là id trong layout (hộp từ nằm ở layout TEXT); chép chính tả và nộp bản ghi cần nhóm có audio.
 * Chạy khi lưu câu và khi lưu nhóm (đổi layout hoặc audio không được làm hỏng câu đã có).
 */
@Component
public class GroupLayoutCheck {

    private final QuestionGroupRepository groups;
    private final QuestionRepository questions;
    private final VideoMediaService videos;

    GroupLayoutCheck(QuestionGroupRepository groups, QuestionRepository questions, VideoMediaService videos) {
        this.groups = groups;
        this.questions = questions;
        this.videos = videos;
    }

    /**
     * Lưu một câu; selfId null khi tạo mới. Dạng không cần nhóm thì bỏ qua. sortOrder null (tạo mới) coi như câu cuối nhóm;
     * chỉ dùng cho mốc 'at' của Video phản xạ.
     */
    public void checkQuestion(QuestionType type, String variant, JsonNode payload, JsonNode key, Long groupId, Long selfId, Integer sortOrder) {
        if (type.layoutKind(payload, variant) == null && !type.needsAudio(variant) && !type.needsGroupVideo(variant)) {
            if (type.usesChoices() && groupId != null) {
                groups.findById(groupId).ifPresent(g -> checkVideo(type, variant, g));
            }
            return;
        }
        QuestionGroup g = groupId == null ? null : groups.findById(groupId).orElse(null);
        if (g == null) {
            throw ApiException.validation("groupId", "Dạng " + type.label(variant) + " phải thuộc một nhóm câu hỏi");
        }
        Set<String> taken = new HashSet<>();
        for (Question q : questions.findByGroupIdAndArchivedAtIsNull(groupId)) {
            LayoutKind other = q.getType().layoutKind(q.getPayload(), q.getVariant());
            if (!q.getId().equals(selfId) && other != null && other.slotBased()) {
                taken.add(q.getPayload().path("slot").asText());
            }
        }
        one(type, variant, payload, key, g, hasAudio(g), taken);
        if (type.isVideoReflex(variant)) {
            List<Mark> marks = new ArrayList<>(reflexMarks(g, selfId));
            marks.add(new Mark(payload.path("at").asInt(), sortOrder == null ? Integer.MAX_VALUE : sortOrder, true));
            requireIncreasing(g, marks);
        }
        if (type == QuestionType.REFLEX_CLIP) {
            requireClipMark(g, payload.path("at").asDouble(), selfId);
        }
    }

    /**
     * D-247: mốc dừng của Clip phản xạ (giây, có phần lẻ) không trùng mốc câu khác của nhóm và nhỏ hơn thời lượng video nếu biết.
     * Thứ tự câu theo mốc nên không ràng buộc với thứ tự soạn.
     */
    private void requireClipMark(QuestionGroup g, double at, Long selfId) {
        Integer duration = g.getVideoAssetId() != null ? videos.durationSec(g.getVideoAssetId()).orElse(null) : g.getVideoDurationSec();
        if (duration != null && at >= duration) {
            throw ApiException.validation("payload.at", "Mốc dừng phải nhỏ hơn thời lượng video (" + duration + " giây)");
        }
        for (Question q : questions.findByGroupIdAndArchivedAtIsNull(g.getId())) {
            if (q.getType() == QuestionType.REFLEX_CLIP && !q.getId().equals(selfId) && q.getPayload() != null
                    && Math.abs(q.getPayload().path("at").asDouble() - at) < 0.05) {
                throw ApiException.validation("payload.at", "Mốc dừng trùng với một câu khác của clip");
            }
        }
    }

    /** Một câu thành viên của nhóm khi kiểm trước khi ghi; tag để người gọi biết lỗi thuộc câu nào. */
    public record Member(QuestionType type, String variant, JsonNode payload, JsonNode key, Integer sortOrder, Object tag) {}

    /**
     * Nhập hàng loạt: kiểm các câu với một nhóm chưa lưu ("nhóm ảo" dựng từ bản nháp) hoặc nhóm đã lưu có nội dung sắp đổi, mà không
     * đụng DB. Trả lỗi theo tag của câu; lỗi chung của nhóm (mốc video) có tag null.
     */
    public Map<Object, ApiException> checkMembers(QuestionGroup g, boolean hasAudio, List<Member> members) {
        Map<Object, ApiException> errors = new LinkedHashMap<>();
        Set<String> taken = new HashSet<>();
        List<Mark> marks = new ArrayList<>();
        for (Member m : members) {
            try {
                one(m.type(), m.variant(), m.payload(), m.key(), g, hasAudio, taken);
            } catch (ApiException e) {
                errors.putIfAbsent(m.tag(), e);
            }
            if (m.type().isVideoReflex(m.variant()) && m.payload() != null) {
                marks.add(new Mark(m.payload().path("at").asInt(), m.sortOrder() == null ? Integer.MAX_VALUE : m.sortOrder(), false));
            }
        }
        try {
            requireIncreasing(g, marks);
        } catch (ApiException e) {
            errors.putIfAbsent(null, e);
        }
        return errors;
    }

    /** Lưu nhóm đã có id: mọi câu còn hiệu lực trong nhóm vẫn phải khớp layout và audio mới. */
    public void checkGroup(QuestionGroup g) {
        checkOwn(g, hasAudio(g));
        for (QuestionGroup child : groups.findByPartId(g.getId())) { // D-182: đổi audio của Phần phải kiểm cả nhóm con
            checkOwn(child, g.getAudioAssetId() != null);
        }
    }

    /** D-182: audio của nhóm, hoặc của Phần cha nếu là nhóm con. */
    private boolean hasAudio(QuestionGroup g) {
        return g.getAudioAssetId() != null
                || (g.getPartId() != null && groups.findById(g.getPartId()).map(p -> p.getAudioAssetId() != null).orElse(false));
    }

    private void checkOwn(QuestionGroup g, boolean hasAudio) {
        Set<String> taken = new HashSet<>();
        for (Question q : questions.findByGroupIdAndArchivedAtIsNull(g.getId())) {
            one(q.getType(), q.getVariant(), q.getPayload(), q.getAnswerKey(), g, hasAudio, taken);
        }
        requireIncreasing(g, reflexMarks(g, null)); // đổi video/thời lượng không được làm mốc cũ vượt hết video
    }

    private record Mark(int at, int order, boolean self) {}

    /** Mốc của các câu Video phản xạ còn hiệu lực trong nhóm (trừ câu selfId). */
    private List<Mark> reflexMarks(QuestionGroup g, Long selfId) {
        List<Mark> out = new ArrayList<>();
        // Câu tạo trong CMS mặc định cùng thứ tự 0: xếp theo id (thứ tự tạo) để sort ổn định phía sau không phụ thuộc thứ tự hàng DB trả về.
        List<Question> rows = new ArrayList<>(questions.findByGroupIdAndArchivedAtIsNull(g.getId()));
        rows.sort(Comparator.comparing(Question::getId));
        for (Question q : rows) {
            if (q.getType().isVideoReflex(q.getVariant()) && !q.getId().equals(selfId) && q.getPayload() != null) {
                out.add(new Mark(q.getPayload().path("at").asInt(), q.getSortOrder(), false));
            }
        }
        return out;
    }

    /** at tăng dần theo thứ tự câu (D-158) và nhỏ hơn thời lượng video nếu biết (file: lúc tải lên; YouTube: số CMS nhập). */
    private void requireIncreasing(QuestionGroup g, List<Mark> marks) {
        Integer duration = g.getVideoAssetId() != null ? videos.durationSec(g.getVideoAssetId()).orElse(null) : g.getVideoDurationSec();
        marks.sort(Comparator.comparingInt(Mark::order).thenComparing(Mark::self)); // cùng thứ tự: câu đang lưu xếp sau
        int prev = -1;
        for (Mark m : marks) {
            String field = m.self() ? "payload.at" : "groupId";
            if (m.at() <= prev) {
                throw ApiException.validation(field, "Mốc dừng phải tăng dần theo thứ tự câu trong nhóm");
            }
            if (duration != null && m.at() >= duration) {
                throw ApiException.validation(field, "Mốc dừng phải nhỏ hơn thời lượng video (" + duration + " giây)");
            }
            prev = m.at();
        }
    }

    private static void checkVideo(QuestionType type, String variant, QuestionGroup g) {
        if (type.needsGroupVideo(variant) && !g.hasVideo()) {
            throw ApiException.validation("groupId", "Dạng " + type.label(variant) + " cần nhóm có video");
        }
        if ((type.needsGroupVideo(variant) || g.isVideoQuiz(type)) && g.getVideoYoutubeId() != null && g.getVideoDurationSec() == null) {
            throw ApiException.validation("videoDurationSec", "Video YouTube của nhóm có câu " + type.label(variant) + " cần nhập thời lượng (giây)");
        }
    }

    private static void one(QuestionType type, String variant, JsonNode payload, JsonNode key, QuestionGroup g, boolean hasAudio,
                            Set<String> taken) {
        if (type.needsAudio(variant) && !hasAudio) {
            throw ApiException.validation("groupId", "Dạng " + type.label(variant) + " cần nhóm có audio");
        }
        checkVideo(type, variant, g);
        LayoutKind kind = type.layoutKind(payload, variant);
        if (kind == null) {
            return;
        }
        if (g.getLayout() == null) {
            throw ApiException.validation("groupId", "Dạng " + type.label() + " cần nhóm có layout " + kind);
        }
        LayoutIndex idx = LayoutIndex.of(g.getLayout());
        if (idx.kind() != kind) {
            throw ApiException.validation("groupId", "Dạng " + type.label() + " cần layout " + kind + ", nhóm đang là " + idx.kind());
        }
        if (kind.slotBased()) {
            String slot = payload.path("slot").asText();
            if (!idx.slots().contains(slot)) {
                throw ApiException.validation("payload.slot", "Chỗ trống \"" + slot + "\" không có trong layout của nhóm");
            }
            if (!taken.add(slot)) {
                throw ApiException.validation("payload.slot", "Chỗ trống \"" + slot + "\" đã có câu khác");
            }
        }
        // OPTIONS, MAP và chỗ trống chọn từ hộp (BANK) lấy đáp án là id có trong layout; chỗ trống gõ chữ hoặc SELECT thì không.
        boolean fromLayout = !kind.slotBased() || "BANK".equals(payload.path("mode").asText());
        if (fromLayout && !idx.ids().contains(key.path("option").asText())) {
            throw ApiException.validation("answerKey.option", "Phải là id có trong layout của nhóm");
        }
    }
}
