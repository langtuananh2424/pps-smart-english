package com.pps.smartenglish.exercise.service;

import com.pps.smartenglish.catalog.service.YoutubeRef;
import com.pps.smartenglish.exercise.content.LayoutRenderer;
import com.pps.smartenglish.exercise.content.RichText;
import com.pps.smartenglish.exercise.domain.QuestionGroup;
import com.pps.smartenglish.exercise.dto.QuestionGroupDtos.CreateGroup;
import com.pps.smartenglish.exercise.dto.QuestionGroupDtos.GroupView;
import com.pps.smartenglish.exercise.dto.QuestionGroupDtos.PatchGroup;
import com.pps.smartenglish.exercise.listening.AudioMediaService;
import com.pps.smartenglish.exercise.repository.QuestionBankRepository;
import com.pps.smartenglish.exercise.repository.QuestionGroupRepository;
import com.pps.smartenglish.exercise.repository.QuestionRepository;
import com.pps.smartenglish.exercise.validation.LayoutValidator;
import com.pps.smartenglish.media.service.VideoMediaService;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.persistence.CmsWrites;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** D-133 (FR-ADM-02): nhóm câu hỏi dùng chung bài đọc. Chạy cho ADMIN và EDITOR. Nhóm còn câu hỏi thì không xóa được. */
@Service
public class CmsGroupService {

    private static final String AUDIT_TYPE = "QUESTION_GROUP";

    private final QuestionGroupRepository groups;
    private final com.pps.smartenglish.exercise.listening.GroupThresholdRepository thresholds;
    private final QuestionBankRepository banks;
    private final QuestionRepository questions;
    private final RichText rich;
    private final CmsWrites writes;
    private final AuditRecorder audit;
    private final AudioMediaService audio;
    private final VideoMediaService video;
    private final LayoutValidator layoutValidator;
    private final GroupLayoutCheck layoutCheck;
    private final LayoutRenderer layoutRenderer;
    private final com.pps.smartenglish.exercise.config.VideoQuizProperties videoProps;
    private final com.pps.smartenglish.exercise.repository.StudentAnswerRepository answers;

    CmsGroupService(QuestionGroupRepository groups, com.pps.smartenglish.exercise.listening.GroupThresholdRepository thresholds, QuestionBankRepository banks, QuestionRepository questions, RichText rich,
                    CmsWrites writes, AuditRecorder audit, AudioMediaService audio, VideoMediaService video,
                    LayoutValidator layoutValidator, GroupLayoutCheck layoutCheck, LayoutRenderer layoutRenderer,
                    com.pps.smartenglish.exercise.config.VideoQuizProperties videoProps,
                    com.pps.smartenglish.exercise.repository.StudentAnswerRepository answers) {
        this.answers = answers;
        this.videoProps = videoProps;
        this.layoutValidator = layoutValidator;
        this.layoutCheck = layoutCheck;
        this.layoutRenderer = layoutRenderer;
        this.audio = audio;
        this.video = video;
        this.groups = groups;
        this.thresholds = thresholds;
        this.banks = banks;
        this.questions = questions;
        this.rich = rich;
        this.writes = writes;
        this.audit = audit;
    }

    /** Nội dung nhóm đã kiểm và làm sạch, chưa ghi: nhập hàng loạt kiểm trước rồi ghi sau (như Prepared của câu hỏi). */
    public record Prepared(String title, String instruction, String passageHtml, Long audioAssetId, String transcriptHtml,
                           Long videoAssetId, String videoYoutubeId, Integer videoDurationSec, JsonNode layout, Integer playLimit,
                           int sortOrder) {

        /** Nội dung đang lưu của nhóm, cùng dạng với bản đã kiểm để so sánh nhập lại. */
        public static Prepared of(QuestionGroup g) {
            return new Prepared(g.getTitle(), g.getInstruction(), g.getPassageHtml(), g.getAudioAssetId(), g.getTranscriptHtml(),
                    g.getVideoAssetId(), g.getVideoYoutubeId(), g.getVideoDurationSec(), g.getLayout(), g.getPlayLimit(), g.getSortOrder());
        }

        /** Bài đọc, audio, script, video, bố cục: phần đổi thì câu đã có lượt làm có thể sai nghĩa. */
        public boolean sameLearnerContent(Prepared o) {
            return java.util.Objects.equals(passageHtml, o.passageHtml) && java.util.Objects.equals(audioAssetId, o.audioAssetId)
                    && java.util.Objects.equals(transcriptHtml, o.transcriptHtml) && java.util.Objects.equals(videoAssetId, o.videoAssetId)
                    && java.util.Objects.equals(videoYoutubeId, o.videoYoutubeId)
                    && java.util.Objects.equals(videoDurationSec, o.videoDurationSec) && java.util.Objects.equals(layout, o.layout);
        }

        /** Nhóm chưa lưu (không id): đủ để GroupLayoutCheck kiểm câu với bản nháp. */
        public QuestionGroup draft(long bankId) {
            var g = new QuestionGroup(bankId, sortOrder, title, instruction, passageHtml);
            fill(g);
            return g;
        }

        public void fill(QuestionGroup g) {
            g.setSortOrder(sortOrder);
            g.setTitle(title);
            g.setInstruction(instruction);
            g.setPassageHtml(passageHtml);
            g.setAudioAssetId(audioAssetId);
            g.setTranscriptHtml(transcriptHtml);
            g.setVideoAssetId(videoAssetId);
            g.setVideoYoutubeId(videoYoutubeId);
            g.setVideoDurationSec(videoDurationSec);
            g.setLayout(layout);
            g.setPlayLimit(playLimit);
        }
    }

    @Transactional
    public GroupView create(long bankId, CreateGroup req) {
        if (!banks.existsById(bankId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "bank_not_found", "Không tìm thấy bộ câu hỏi");
        }
        var p = prepare(req);
        var group = new QuestionGroup(bankId, 0, null, null, null);
        p.fill(group);
        attach(group, req.partId());
        requireChildEmpty(p, group.getPartId() != null);
        var after = view(writes.save(groups, group, "conflict", "Không lưu được nhóm câu hỏi"));
        audit.record("CREATE", AUDIT_TYPE, after.id(), null, after);
        return after;
    }

    /** Kiểm và làm sạch như create nhưng không ghi, không đọc Phần cha (partId của req bị bỏ qua). */
    public Prepared prepare(CreateGroup req) {
        String passage = passage(req.passageHtml());
        Long audioId = audioId(req.audioAssetId());
        String transcript = passage(req.transcriptHtml());
        Long videoId = videoId(req.videoAssetId());
        String youtube = youtubeId(req.videoYoutube());
        Integer duration = youtube == null ? null : durationSec(req.videoDurationSec());
        if (videoId != null && youtube != null) {
            throw ApiException.validation("videoAssetId", "Chỉ chọn file tải lên hoặc link YouTube, không chọn cả hai");
        }
        return new Prepared(blankToNull(req.title()), blankToNull(req.instruction()), passage, audioId, transcript, videoId, youtube,
                duration, layoutOf(req.layout()), req.playLimit(), req.sortOrder() == null ? 0 : req.sortOrder());
    }

    /** D-182: nhóm con không mang bài đọc, audio, script, video hay số lần nghe riêng. */
    public static void requireChildEmpty(Prepared p, boolean hasPart) {
        var g = p.draft(0);
        g.setPartId(hasPart ? 0L : null);
        requireChildEmpty(g);
    }

    /** Ghi nhóm đã kiểm (nhập hàng loạt); không ghi nhật ký, người gọi ghi một lần cho cả lô. */
    @Transactional
    public QuestionGroup insert(long bankId, Prepared p, Long partId, String externalKey, Long batchId) {
        var group = new QuestionGroup(bankId, 0, null, null, null);
        p.fill(group);
        group.setExternalKey(externalKey);
        group.setImportBatchId(batchId);
        attach(group, partId);
        requireChildEmpty(group);
        return writes.save(groups, group, "conflict", "Không lưu được nhóm câu hỏi");
    }

    /** Cập nhật nhóm đã có theo bản đã kiểm (nhập lại theo khóa). Ghi đè mọi trường nội dung, giữ khóa. */
    @Transactional
    public QuestionGroup update(long id, Prepared p, Long partId) {
        QuestionGroup g = find(id);
        boolean hadVideo = g.hasVideo();
        p.fill(g);
        if (hadVideo != g.hasVideo()) {
            requireQuizScopeUnlocked(id);
        }
        attach(g, partId);
        requireChildEmpty(g);
        return writes.save(groups, g, "conflict", "Không lưu được nhóm câu hỏi");
    }

    @Transactional
    public GroupView patch(long id, PatchGroup req) {
        QuestionGroup g = find(id);
        var before = view(g);
        boolean hadVideo = g.hasVideo();
        if (req.title() != null) {
            g.setTitle(blankToNull(req.title()));
        }
        if (req.instruction() != null) {
            g.setInstruction(blankToNull(req.instruction()));
        }
        if (req.passageHtml() != null) {
            g.setPassageHtml(passage(req.passageHtml()));
        }
        if (req.audioAssetId() != null) {
            g.setAudioAssetId(req.audioAssetId().isNull() ? null : audioId(longOf(req.audioAssetId(), "audioAssetId")));
        }
        if (req.transcriptHtml() != null) {
            g.setTranscriptHtml(passage(req.transcriptHtml()));
        }
        if (req.videoAssetId() != null) {
            g.setVideoAssetId(req.videoAssetId().isNull() ? null : videoId(longOf(req.videoAssetId(), "videoAssetId")));
        }
        if (req.videoYoutube() != null) {
            g.setVideoYoutubeId(req.videoYoutube().isNull() ? null : youtubeId(req.videoYoutube().asText()));
        }
        if (req.videoDurationSec() != null) {
            g.setVideoDurationSec(req.videoDurationSec().isNull() ? null : durationSec(intOf(req.videoDurationSec(), "videoDurationSec")));
        }
        if (g.getVideoYoutubeId() == null) {
            g.setVideoDurationSec(null); // chỉ video YouTube có thời lượng nhập tay
        }
        requireOneVideo(g);
        if (hadVideo != g.hasVideo()) {
            requireQuizScopeUnlocked(id); // thêm/gỡ hết video đổi câu chọn thành/khỏi quiz video, tiến độ cũ bị tính lại
        }
        if (req.layout() != null) {
            g.setLayout(layoutOf(req.layout()));
        }
        if (req.partId() != null) {
            attach(g, req.partId().isNull() ? null : longOf(req.partId(), "partId"));
        }
        if (req.playLimit() != null) {
            g.setPlayLimit(req.playLimit().isNull() ? null : intOf(req.playLimit(), "playLimit"));
        }
        requireChildEmpty(g);
        if (req.layout() != null || req.audioAssetId() != null || req.videoAssetId() != null || req.videoYoutube() != null
                || req.videoDurationSec() != null || req.partId() != null) {
            layoutCheck.checkGroup(g); // sau khi áp partId: câu đang dùng nhóm vẫn phải khớp layout và audio mới
        }
        if (req.sortOrder() != null) {
            g.setSortOrder(req.sortOrder());
        }
        var after = view(writes.save(groups, g, "conflict", "Không lưu được nhóm câu hỏi"));
        audit.record("UPDATE", AUDIT_TYPE, id, before, after);
        return after;
    }

    private void requireQuizScopeUnlocked(long groupId) {
        if (answers.existsChoiceAnswerInGroup(groupId)) {
            throw new ApiException(HttpStatus.CONFLICT, "has_submissions", "Nhóm có câu chọn đã có bài nộp: không thêm hoặc gỡ hết video được");
        }
    }

    /** Còn câu hỏi trong nhóm thì in_use; khóa ngoại là chốt cuối cho trường hợp tranh chấp. */
    @Transactional
    public void delete(long id) {
        QuestionGroup g = find(id);
        if (questions.existsByGroupId(id)) {
            throw CmsWrites.inUse();
        }
        if (groups.existsByPartId(id)) {
            throw new ApiException(HttpStatus.CONFLICT, "group_has_children", "Bài còn các phần bên trong, hãy xóa hoặc tách các phần đó trước");
        }
        audit.record("DELETE", AUDIT_TYPE, id, view(g), null);
        writes.delete(groups, g);
    }

    /** Nhóm của một bộ theo sortOrder; một lần dựng HTML cho cả danh sách. */
    @Transactional(readOnly = true)
    public List<GroupView> ofBank(long bankId) {
        return views(groups.findByBankIdOrderBySortOrderAscIdAsc(bankId));
    }

    /** D-182: gắn vào Phần (null = tách). Phần cùng bộ, một cấp: Phần không có cha, nhóm đã có con không thành nhóm con. */
    private void attach(QuestionGroup g, Long partId) {
        if (partId != null) {
            // Khóa Phần đích và nhóm đang gắn để hai PATCH đồng thời không tạo lồng hai cấp; kiểm sau khi khóa.
            QuestionGroup part = groups.lockById(partId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "group_not_found", "Không tìm thấy Phần"));
            if (!part.getBankId().equals(g.getBankId())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "part_other_bank", "Phần phải cùng bộ câu hỏi");
            }
            if (g.getId() != null) {
                groups.lockById(g.getId());
            }
            if (g.getId() != null && g.getPartId() == null && thresholds.existsByGroupId(g.getId())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "group_has_threshold", "Nhóm đang có ngưỡng Luyện ép, hãy gỡ ngưỡng trước khi gắn vào Phần");
            }
            if (part.getPartId() != null || partId.equals(g.getId()) || (g.getId() != null && groups.existsByPartId(g.getId()))) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "part_nested", "Chỉ một cấp: Phần không nằm trong Phần khác");
            }
        }
        g.setPartId(partId);
    }

    /** D-182: nhóm con dùng bài đọc, audio, script, video, số lần nghe của Phần cha, không mang riêng. */
    private static void requireChildEmpty(QuestionGroup g) {
        if (g.getPartId() != null && (g.getPassageHtml() != null || g.getAudioAssetId() != null || g.getTranscriptHtml() != null
                || g.getVideoAssetId() != null || g.getVideoYoutubeId() != null)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "group_child_content", "Nhóm con không có bài đọc, audio, script hay video riêng");
        }
        if (g.getPartId() != null && g.getPlayLimit() != null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "group_child_play_limit", "Số lần nghe chỉ đặt cho Phần, không đặt cho nhóm con");
        }
    }

    /** null hoặc JSON null = không có layout; còn lại phải qua LayoutValidator. */
    private com.fasterxml.jackson.databind.JsonNode layoutOf(com.fasterxml.jackson.databind.JsonNode raw) {
        return raw == null || raw.isNull() ? null : layoutValidator.validate(raw);
    }

    /** Rỗng sau khi làm sạch (không chữ, không ảnh) = không có bài đọc. */
    private String passage(String html) {
        if (html == null) {
            return null;
        }
        var s = rich.sanitize(html);
        rich.requireReady(s.assetIds());
        return s.text().isEmpty() && s.assetIds().isEmpty() ? null : s.html();
    }

    /** Audio phải READY và đúng loại; null = không có audio. */
    private Long audioId(Long id) {
        return id == null ? null : audio.requireAudio(id).getId();
    }

    /** Video phải READY và đúng loại; null = không có video file. */
    private Long videoId(Long id) {
        return id == null ? null : video.requireQuizVideo(id).getId();
    }

    /** Link/mã YouTube chuẩn hóa về mã 11 ký tự; rỗng = không có. */
    private static String youtubeId(String raw) {
        return raw == null || raw.isBlank() ? null : YoutubeRef.normalize(raw, "videoYoutube");
    }

    /** Thời lượng YouTube (giây) trong 1..maxDurationSec; null = chưa nhập. */
    private Integer durationSec(Integer sec) {
        if (sec != null && (sec < 1 || sec > videoProps.maxDurationSec())) {
            throw ApiException.validation("videoDurationSec", "Phải từ 1 đến " + videoProps.maxDurationSec() + " giây");
        }
        return sec;
    }

    /** Tối đa một nguồn video; kiểm trên trạng thái cuối nên đổi nguồn trong một PATCH vẫn được. */
    private static void requireOneVideo(QuestionGroup g) {
        if (g.getVideoAssetId() != null && g.getVideoYoutubeId() != null) {
            throw ApiException.validation("videoAssetId", "Chỉ chọn file tải lên hoặc link YouTube, không chọn cả hai");
        }
    }

    /** Như longOf nhưng chặn số vượt int, tránh bị cắt âm thầm. */
    private static int intOf(com.fasterxml.jackson.databind.JsonNode n, String field) {
        long v = longOf(n, field);
        if (v > Integer.MAX_VALUE) {
            throw ApiException.validation(field, "Quá lớn");
        }
        return (int) v;
    }

    private static Long longOf(com.fasterxml.jackson.databind.JsonNode n, String field) {
        if (!n.isIntegralNumber() || n.asLong() <= 0) {
            throw ApiException.validation(field, "Phải là số nguyên dương hoặc null");
        }
        return n.asLong();
    }

    private GroupView view(QuestionGroup g) {
        return views(List.of(g)).get(0);
    }

    private List<GroupView> views(List<QuestionGroup> rows) {
        Map<String, String> html = rich.render(rows.stream().flatMap(g -> java.util.stream.Stream.of(g.getPassageHtml(), g.getTranscriptHtml())).toList());
        var layouts = layoutRenderer.render(rows);
        var durations = audio.durations(rows.stream().map(QuestionGroup::getAudioAssetId).filter(java.util.Objects::nonNull).toList());
        var videoUrls = video.signedUrls(rows.stream().map(QuestionGroup::getVideoAssetId).filter(java.util.Objects::nonNull).toList());
        return rows.stream().map(g -> new GroupView(g.getId(), g.getBankId(), g.getSortOrder(), g.getTitle(), g.getInstruction(),
                g.getPassageHtml() == null ? null : html.get(g.getPassageHtml()), g.getAudioAssetId(),
                g.getAudioAssetId() == null ? null : durations.getOrDefault(g.getAudioAssetId(), java.util.Optional.empty()).orElse(null),
                g.getTranscriptHtml() == null ? null : html.get(g.getTranscriptHtml()), g.getVideoAssetId(), g.getVideoYoutubeId(),
                g.getVideoDurationSec(), layouts.get(g.getId()), g.getPartId(), g.getPlayLimit(),
                g.getVideoAssetId() == null ? null : videoUrls.get(g.getVideoAssetId()))).toList();
    }

    private QuestionGroup find(long id) {
        return groups.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "group_not_found", "Không tìm thấy nhóm câu hỏi"));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
