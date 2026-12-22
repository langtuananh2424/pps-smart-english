package com.pps.smartenglish.ai.reflexclip;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pps.smartenglish.ai.config.ReflexClipProperties;
import com.pps.smartenglish.ai.domain.AiJobKind;
import com.pps.smartenglish.ai.domain.AiTask;
import com.pps.smartenglish.ai.reflexclip.ReflexClipQuestionSource.ClipQuestion;
import com.pps.smartenglish.ai.service.AiJobService;
import com.pps.smartenglish.ai.service.AiQuotaService;
import com.pps.smartenglish.ai.service.AttemptLinks;
import com.pps.smartenglish.ai.speaking.SpeakingQuestionSource;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * D-248 (docs/ba/reflex-clip-spec.md): tiến độ ba bước của Clip phản xạ trong một lượt. Máy chủ quyết bước nào đã mở, suy ra từ dữ liệu:
 * WRITE còn câu chưa đạt và còn vòng (hoặc vòng đang chấm); REHEARSE còn câu chưa tập nói; PERFORM nói theo clip. Kết quả bước viết
 * (đạt/chưa đạt, nhận xét, bản sửa ở vòng cuối) hiện ngay trong lượt: ngoại lệ có chủ đích của D-147 như D-177, không có điểm số.
 */
@Service
public class ReflexClipService {

    public static final String WRITE = "WRITE";
    public static final String REHEARSE = "REHEARSE";
    public static final String PERFORM = "PERFORM";

    public record RoundItem(Long questionId, String text) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record QuestionView(long questionId, String prompt, String hint, double at, int maxSeconds, String answer, Integer round,
                               Boolean passed, String level, String note, String correction, boolean rehearsed) {}

    /**
     * round: vòng đang chấm hoặc vòng kế tiếp sẽ nộp (bước WRITE), vòng đã chấm cuối cùng (bước sau). openQuestionIds: câu phải viết ở vòng
     * kế tiếp. rehearse*: ngưỡng đo trên máy học viên cho bước tập nói.
     */
    public record View(String stage, int round, int maxRounds, boolean pending, List<Long> openQuestionIds, List<QuestionView> questions,
                       int maxAnswerChars, double rehearseVoicedRatio, double rehearseSecondsPerWord) {}

    private final ReflexClipQuestionSource source;
    private final ReflexClipAnswerRepository answers;
    private final AttemptLinks attempts;
    private final SpeakingQuestionSource speaking;
    private final AiJobService aiJobs;
    private final AiQuotaService quota;
    private final ReflexClipProperties props;
    private final ObjectMapper mapper;

    ReflexClipService(ReflexClipQuestionSource source, ReflexClipAnswerRepository answers, AttemptLinks attempts, SpeakingQuestionSource speaking,
                      AiJobService aiJobs, AiQuotaService quota, ReflexClipProperties props, ObjectMapper mapper) {
        this.source = source;
        this.answers = answers;
        this.attempts = attempts;
        this.speaking = speaking;
        this.aiJobs = aiJobs;
        this.quota = quota;
        this.props = props;
        this.mapper = mapper;
    }

    /** Lượt người khác thì 404; bộ không phải Clip phản xạ thì 400. Xem được cả sau khi nộp (màn kết quả hiện câu đã viết). */
    @Transactional(readOnly = true)
    public View view(long userId, long attemptId) {
        attempts.requireOwned(userId, attemptId);
        return view(state(attemptId, requireClip(attemptId)));
    }

    /**
     * Nộp một vòng viết: đúng các câu còn chưa đạt, mỗi câu một câu trả lời. Trừ lượt (REFLEX_CLIP_WRITE) rồi xếp job chấm cả vòng một lần.
     * Bài giáo viên giao không trừ lượt (D-130). Hết lượt thì 402 và không lưu gì.
     */
    @Transactional
    public View submitRound(long userId, long attemptId, List<RoundItem> items) {
        List<ClipQuestion> qs = requireClip(attemptId);
        attempts.requireOpen(userId, attemptId, qs.get(0).id());
        attempts.requireOpenLocked(attemptId); // hai vòng nộp đồng thời chạy tuần tự
        State st = state(attemptId, qs);
        if (!WRITE.equals(st.stage) || st.pending) {
            throw new ApiException(HttpStatus.CONFLICT, "clip_round_closed", st.pending ? "Cam đang chấm vòng trước" : "Bước viết đã xong");
        }
        Map<Long, String> texts = texts(items, st.open);
        boolean last = st.round >= props.maxRounds();
        ObjectNode in = mapper.createObjectNode().put("round", st.round).put("final", last);
        var arr = in.putArray("items");
        for (ClipQuestion q : qs) {
            if (texts.containsKey(q.id())) {
                var item = arr.addObject().put("id", q.id()).put("question", q.prompt()).put("answer", texts.get(q.id()));
                if (q.sampleAnswer() != null) {
                    item.put("sampleAnswer", q.sampleAnswer());
                }
            }
        }
        long jobId;
        if (attempts.isAssigned(attemptId)) {
            jobId = aiJobs.enqueueUncharged(userId, AiJobKind.REFLEX_CLIP_WRITE_GRADE, in, attemptId);
        } else {
            Long courseId = speaking.find(qs.get(0).id(), userId, false, attemptId).courseId();
            jobId = aiJobs.enqueueCharged(userId, AiJobKind.REFLEX_CLIP_WRITE_GRADE, in, null, attemptId, AiTask.REFLEX_CLIP_WRITE, courseId)
                    .orElseThrow(quota::exhausted);
        }
        for (var e : texts.entrySet()) {
            answers.save(new ReflexClipAnswer(attemptId, e.getKey(), st.round, e.getValue(), jobId));
        }
        return view(state(attemptId, qs));
    }

    /** Bước 2: đánh dấu đã tập nói xong một câu (máy học viên đã đo có nói). Chỉ mở sau bước viết. Gọi lại thì không đổi gì. */
    @Transactional
    public View rehearse(long userId, long attemptId, long questionId) {
        List<ClipQuestion> qs = requireClip(attemptId);
        attempts.requireOpen(userId, attemptId, questionId);
        if (qs.stream().noneMatch(q -> q.id() == questionId)) {
            throw ApiException.validation("questionId", "Câu không thuộc clip");
        }
        if (WRITE.equals(state(attemptId, qs).stage)) {
            throw new ApiException(HttpStatus.CONFLICT, "clip_stage_locked", "Hãy làm xong bước viết trước khi tập nói");
        }
        answers.markRehearsed(attemptId, questionId);
        return view(state(attemptId, qs));
    }

    /** Gọi lúc xin quyền tải bản ghi của câu Clip phản xạ: chỉ nói theo clip khi đã xong bước viết và tập nói. */
    @Transactional(readOnly = true)
    public void requirePerform(long attemptId) {
        List<ClipQuestion> qs = source.questions(attemptId);
        if (!qs.isEmpty() && !PERFORM.equals(state(attemptId, qs).stage)) {
            throw new ApiException(HttpStatus.CONFLICT, "clip_stage_locked", "Hãy làm xong bước viết và tập nói trước khi nói theo clip");
        }
    }

    private List<ClipQuestion> requireClip(long attemptId) {
        List<ClipQuestion> qs = source.questions(attemptId);
        if (qs.isEmpty()) {
            throw ApiException.validation("attemptId", "Lượt này không phải Clip phản xạ");
        }
        return qs;
    }

    /** Đúng các câu cần viết của vòng, không thừa không thiếu không trùng; chữ cắt khoảng trắng, không rỗng, không quá giới hạn. */
    private Map<Long, String> texts(List<RoundItem> items, Set<Long> expected) {
        if (items == null || items.isEmpty()) {
            throw ApiException.validation("answers", "Cần câu trả lời cho các câu của vòng");
        }
        Map<Long, String> out = new LinkedHashMap<>();
        for (RoundItem i : items) {
            if (i == null || i.questionId() == null || !expected.contains(i.questionId()) || out.containsKey(i.questionId())) {
                throw ApiException.validation("answers", "Câu trả lời không khớp các câu của vòng này");
            }
            String t = i.text() == null ? "" : i.text().strip();
            if (t.isEmpty() || t.length() > props.maxAnswerChars()) {
                throw ApiException.validation("answers", "Mỗi câu trả lời từ 1 đến " + props.maxAnswerChars() + " ký tự");
            }
            out.put(i.questionId(), t);
        }
        if (!out.keySet().equals(expected)) {
            throw ApiException.validation("answers", "Cần trả lời đủ các câu của vòng này");
        }
        return out;
    }

    private static final class State {
        List<ClipQuestion> questions;
        Map<Long, ReflexClipAnswer> latest = new HashMap<>();
        Set<Long> passed = new HashSet<>();
        Set<Long> open = new java.util.LinkedHashSet<>();
        Set<Long> rehearsed = new HashSet<>();
        boolean pending;
        int round;
        String stage;
    }

    private State state(long attemptId, List<ClipQuestion> qs) {
        State st = new State();
        st.questions = qs;
        int graded = 0;
        int pendingRound = 0;
        for (var a : answers.findByAttemptIdOrderByRoundAscIdAsc(attemptId)) { // vòng tăng dần: vòng sau ghi đè
            st.latest.put(a.getQuestionId(), a);
            if (!a.isGraded()) {
                st.pending = true;
                pendingRound = a.getRound();
            } else {
                graded = Math.max(graded, a.getRound());
                if (Boolean.TRUE.equals(a.getPassed())) {
                    st.passed.add(a.getQuestionId());
                }
            }
        }
        qs.stream().map(ClipQuestion::id).filter(id -> !st.passed.contains(id)).forEach(st.open::add);
        st.rehearsed.addAll(answers.rehearsedQuestionIds(attemptId));
        boolean writeDone = !st.pending && graded >= 1 && (st.open.isEmpty() || graded >= props.maxRounds());
        st.round = st.pending ? pendingRound : writeDone ? graded : graded + 1;
        boolean rehearseDone = qs.stream().allMatch(q -> st.rehearsed.contains(q.id()));
        st.stage = !writeDone ? WRITE : !rehearseDone ? REHEARSE : PERFORM;
        return st;
    }

    private View view(State st) {
        List<QuestionView> out = new ArrayList<>();
        for (ClipQuestion q : st.questions) {
            ReflexClipAnswer a = st.latest.get(q.id());
            boolean graded = a != null && a.isGraded();
            out.add(new QuestionView(q.id(), q.prompt(), q.hint(), q.at(), q.maxSeconds(), a == null ? null : a.getAnswerText(),
                    a == null ? null : a.getRound(), graded ? a.getPassed() : null, graded ? a.getLevel() : null, graded ? a.getNote() : null,
                    graded ? a.getCorrection() : null, st.rehearsed.contains(q.id())));
        }
        List<Long> open = WRITE.equals(st.stage) && !st.pending ? List.copyOf(st.open) : List.of();
        return new View(st.stage, st.round, props.maxRounds(), st.pending, open, out, props.maxAnswerChars(),
                props.rehearseVoicedRatio(), props.rehearseSecondsPerWord());
    }
}
