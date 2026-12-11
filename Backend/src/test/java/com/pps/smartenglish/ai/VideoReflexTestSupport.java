package com.pps.smartenglish.ai;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.ai.dto.ReflexCriterion;
import com.pps.smartenglish.ai.dto.ReflexWritingGrade;
import com.pps.smartenglish.support.FakeStorageConfig.FakeStorage;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

/** Dữ liệu và thao tác chung của test Video phản xạ: câu có nhóm video, lượt, một lần ghi, một lần viết. */
public abstract class VideoReflexTestSupport extends AiTestSupport {

    @Autowired FakeStorage storage;

    /** Bước Viết chấm GV: pct là bội số của 10, chia đều thành 5 checkpoint 0, 0.5, 1. */
    protected static ReflexWritingGrade grade(int pct) {
        double left = pct / 20.0;
        var cps = new java.util.ArrayList<Double>();
        for (int i = 0; i < 5; i++) {
            double v = Math.min(1, left);
            cps.add(v);
            left -= v;
        }
        return new ReflexWritingGrade(new ReflexCriterion(cps, 100), List.of(), 0, "fb", "I went home after school and did my homework.", "Luyện chia động từ quá khứ ở went, did.");
    }

    protected static byte[] wav(double seconds) {
        int data = (int) (seconds * 32000);
        var b = ByteBuffer.allocate(44 + data).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt(36 + data).put("WAVE".getBytes()).put("fmt ".getBytes()).putInt(16).putShort((short) 1)
                .putShort((short) 1).putInt(16000).putInt(32000).putShort((short) 2).putShort((short) 16)
                .put("data".getBytes()).putInt(data);
        return b.array();
    }

    /** Bộ có một nhóm video (YouTube 300 giây) và một câu thuộc nhóm. */
    protected long reflexQuestion(long bank, String variant, String payload) {
        long group = insert("question_groups", Map.of("bank_id", bank, "sort_order", 0, "video_youtube_id", "dQw4w9WgXcQ", "video_duration_sec", 300));
        long q = speakingQuestion(bank, variant, 1, "Câu video", payload, null);
        jdbc.update("update questions set group_id = ? where id = ?", group, q);
        return q;
    }

    protected long startAttempt(Account u, long bank) throws Exception {
        return idOf(postJson("/api/banks/" + bank + "/attempts", u, Map.of()).andExpect(status().isCreated()), "id");
    }

    protected ResultActions permit(Account u, long q, long attempt) throws Exception {
        guard.resetRateLimit(u.id());
        return postJson("/api/speaking/submissions", u, Map.of("questionId", q, "attemptId", attempt));
    }

    /** Ghi một lần: xin quyền, đưa WAV lên kho giả, xác nhận. */
    protected long record(Account u, long q, long attempt) throws Exception {
        return record(u, q, attempt, 12);
    }

    protected long record(Account u, long q, long attempt, double seconds) throws Exception {
        long id = idOf(permit(u, q, attempt).andExpect(status().isCreated()), "submissionId");
        storage.put(jdbc.queryForObject("select object_key from speaking_submissions where id = ?", String.class, id), wav(seconds));
        guard.resetRateLimit(u.id());
        postJson("/api/speaking/submissions/" + id + "/complete", u, Map.of()).andExpect(status().isAccepted());
        return id;
    }

    protected ResultActions writeOnce(Account u, long q, long attempt) throws Exception {
        long session = idOf(postJson("/api/writing/sessions", u, Map.of("questionId", q, "attemptId", attempt)).andExpect(status().isCreated()), "sessionId");
        guard.resetRateLimit(u.id());
        return postJson("/api/writing/sessions/" + session + "/submit", u, Map.of("finalText", "I went home after school and I did my homework because my mother asked me to finish it."), UUID.randomUUID().toString());
    }
}
