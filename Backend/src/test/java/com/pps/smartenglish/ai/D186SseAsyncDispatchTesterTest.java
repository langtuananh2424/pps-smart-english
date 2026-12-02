package com.pps.smartenglish.ai;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** D-186: luồng SSE của job (khu Học viên) đi qua lần dispatch ASYNC mà LearnerApiInterceptor không chặn nhầm. */
class D186SseAsyncDispatchTesterTest extends AiTestSupport {

    private static final String ESSAY = "I agree with online learning because it is flexible. However, students need discipline.";

    @Test
    void asyncDispatchOfJobStreamIsNotRejectedByLearnerZone() throws Exception {
        var u = student(1);
        long session = newSession(u, writingQuestion(bank(true)));
        long jobId = idOf(postJson("/api/writing/sessions/" + session + "/submit", u, Map.of("finalText", ESSAY), UUID.randomUUID().toString())
                .andExpect(status().isAccepted()), "jobId");
        runner.runDueNow();

        MvcResult first = send(MockMvcRequestBuilders.get("/api/ai/jobs/" + jobId + "/stream"), u.accessToken()).andReturn();
        assertTrue(first.getRequest().isAsyncStarted(), "SSE phải chạy bất đồng bộ");
        var res = mvc.perform(asyncDispatch(first)).andExpect(status().isOk()).andReturn().getResponse();
        String body = res.getContentAsString();
        assertTrue(body.contains("event:result"), body);
        assertFalse(body.contains("forbidden"), body);
    }
}
