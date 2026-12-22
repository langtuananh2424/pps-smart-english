package com.pps.smartenglish.ai.reflexclip;

import com.pps.smartenglish.ai.config.ReflexClipProperties;
import com.pps.smartenglish.ai.domain.AiJob;
import com.pps.smartenglish.ai.domain.AiJobKind;
import com.pps.smartenglish.ai.dto.ReflexClipWriteGrades;
import com.pps.smartenglish.ai.provider.AiCall;
import com.pps.smartenglish.ai.provider.AiCallException;
import com.pps.smartenglish.ai.provider.AiGradingProvider;
import com.pps.smartenglish.ai.service.Prompts;
import com.pps.smartenglish.ai.worker.AiJobHandler;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * D-247: chấm một vòng viết của Clip phản xạ, mọi câu của vòng trong một lần gọi Cam. Đạt = đúng ý (RIGHT) và không có lỗi nặng.
 * Bản sửa chỉ giữ ở vòng cuối cho câu chưa đạt (spec mục 3.1 bước 6). Thiếu id hoặc sai mức thì thử lại thay vì ghi kết quả lệch.
 */
@Component
class ReflexClipWriteGradeHandler implements AiJobHandler {

    private static final Set<String> LEVELS = Set.of("RIGHT", "PARTIAL", "WRONG");

    private final AiGradingProvider provider;
    private final Prompts prompts;
    private final ReflexClipAnswerRepository answers;
    private final ReflexClipProperties props;

    ReflexClipWriteGradeHandler(AiGradingProvider provider, Prompts prompts, ReflexClipAnswerRepository answers, ReflexClipProperties props) {
        this.provider = provider;
        this.prompts = prompts;
        this.answers = answers;
        this.props = props;
    }

    @Override
    public AiJobKind kind() {
        return AiJobKind.REFLEX_CLIP_WRITE_GRADE;
    }

    @Override
    public Completion execute(AiJob job) throws AiCallException {
        var in = job.getInput();
        boolean last = in.path("final").asBoolean();
        Set<Long> expected = new HashSet<>();
        in.path("items").forEach(i -> expected.add(i.path("id").asLong()));
        String user = "Yêu cầu bản sửa: " + (last ? "CÓ" : "KHÔNG") + "\n"
                + "Các mục cần chấm:\n===\n" + in.path("items") + "\n===\n";
        var result = provider.complete(new AiCall<>(prompts.reflexClipWrite(), user, ReflexClipWriteGrades.class, props.writeMaxTokens()));
        Map<Long, ReflexClipWriteGrades.Item> byId = new HashMap<>();
        if (result.data().items() != null) {
            for (var g : result.data().items()) {
                if (expected.contains(g.id()) && g.level() != null && LEVELS.contains(g.level())) {
                    byId.put(g.id(), g);
                }
            }
        }
        if (byId.size() != expected.size()) {
            throw new AiCallException(true, "Kết quả chấm vòng viết thiếu hoặc sai id so với đầu vào", result.usage(), null);
        }
        return new Completion(result.data(), result.usage(), j -> {
            for (ReflexClipAnswer a : answers.findByJobId(j.getId())) {
                var g = byId.get(a.getQuestionId());
                if (g == null) {
                    continue;
                }
                boolean passed = "RIGHT".equals(g.level()) && !g.seriousError();
                String correction = last && !passed && g.correction() != null && !g.correction().isBlank() ? g.correction().strip() : null;
                a.grade(g.level(), g.seriousError(), passed, g.note() == null ? "" : g.note().strip(), correction);
                answers.save(a);
            }
        });
    }
}
