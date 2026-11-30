package com.pps.smartenglish.ai.worker;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pps.smartenglish.ai.config.VideoReflexProperties;
import com.pps.smartenglish.ai.domain.AiJob;
import com.pps.smartenglish.ai.dto.ReflexWritingGrade;
import com.pps.smartenglish.ai.provider.AiCall;
import com.pps.smartenglish.ai.provider.AiCallException;
import com.pps.smartenglish.ai.provider.AiGradingProvider;
import com.pps.smartenglish.ai.reflex.ReflexScoring;
import com.pps.smartenglish.ai.service.AttemptAiScores;
import com.pps.smartenglish.ai.service.Prompts;
import org.springframework.stereotype.Component;

/**
 * D-177: bước Viết của VIDEO_SHORT chấm GV (rubric v3 kiểu Cambridge), điểm = scorePercent so với ngưỡng writePassPct. Lần nộp cuối chưa
 * đạt (wantCorrection) mới có bản sửa và cách luyện; các lần trước không có gì ngoài nhận xét ngắn (D-147).
 */
@Component
class ReflexWritingGrader {

    private static final int MAX_TOKENS = 1200;

    private final AiGradingProvider provider;
    private final Prompts prompts;
    private final AttemptAiScores scores;
    private final VideoReflexProperties props;
    private final ObjectMapper mapper;

    ReflexWritingGrader(AiGradingProvider provider, Prompts prompts, AttemptAiScores scores, VideoReflexProperties props, ObjectMapper mapper) {
        this.provider = provider;
        this.prompts = prompts;
        this.scores = scores;
        this.props = props;
        this.mapper = mapper;
    }

    AiJobHandler.Completion execute(AiJob job) throws AiCallException {
        var in = job.getInput();
        boolean wantCorrection = in.path("wantCorrection").asBoolean();
        int words = in.path("wordCount").asInt();
        String user = "Đề bài: " + in.path("task").asText() + "\n"
                + "Số từ máy đã đếm: " + words + "\n"
                + "Yêu cầu bản sửa và cách luyện: " + (wantCorrection ? "CÓ" : "KHÔNG") + "\n"
                + "Bài viết:\n===\n" + in.path("text").asText() + "\n===\n";
        var result = provider.complete(new AiCall<>(prompts.reflexWritingRubric(), user, ReflexWritingGrade.class, MAX_TOKENS));
        var g = result.data();
        int percent;
        try {
            percent = ReflexScoring.writing(g.gv(), g.gates(), g.redGrammarErrors(), words);
        } catch (IllegalArgumentException e) {
            throw new AiCallException(true, "Kết quả chấm bước Viết không hợp lệ: " + e.getMessage(), result.usage(), e);
        }
        ObjectNode out = mapper.createObjectNode();
        out.put("scorePercent", percent);
        out.putArray("criteria").addObject().put("code", ReflexScoring.GV).put("name", ReflexScoring.NAMES.get(ReflexScoring.GV)).put("percent", percent);
        out.put("markedAnswer", in.path("text").asText()); // bước Viết không tô lỗi; giữ trường để màn xem phiên viết không vỡ
        out.put("wordCount", words);
        out.put("copiedWords", in.path("copiedWords").asInt());
        out.put("feedback", g.feedback());
        if (wantCorrection && percent < props.writePassPct() && g.correctedAnswer() != null && !g.correctedAnswer().isBlank()) {
            out.put("correctedAnswer", g.correctedAnswer());
            out.put("practiceTip", g.practiceTip() == null ? "" : g.practiceTip());
        }
        return new AiJobHandler.Completion(out, result.usage(), j -> scores.onWritingGraded(in.path("sessionId").asLong(), out));
    }
}
