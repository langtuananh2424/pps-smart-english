package com.pps.smartenglish.retention;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.ai.AiTestSupport;
import com.pps.smartenglish.retention.service.NotificationService;
import com.pps.smartenglish.retention.service.StreakReminderService;
import com.pps.smartenglish.support.FakePushConfig;
import com.pps.smartenglish.support.FakePushConfig.FakePushSender;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

@Import(FakePushConfig.class)
class NotificationSettingsApiTest extends AiTestSupport {

    private static final String PATH = "/api/me/notification-settings";

    @Autowired NotificationService notifications;
    @Autowired StreakReminderService reminders;
    @Autowired FakePushSender push;

    @Test
    void settingsDefaultToEnabledAndAreScopedToTheAuthenticatedAccount() throws Exception {
        var owner = student(0);
        var other = student(0);
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        putSettings(null, Map.of("group", "GRADING", "enabled", false)).andExpect(status().isUnauthorized());

        getJson(PATH, owner).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].group", contains("REMINDERS", "GRADING", "CLASS", "SUPPORT")))
                .andExpect(jsonPath("$[*].enabled", contains(true, true, true, true)));

        setEnabled(owner, "GRADING", false).andExpect(jsonPath("$[*].enabled", contains(true, false, true, true)));
        setEnabled(owner, "GRADING", false).andExpect(status().isOk());
        assertEquals(1, count("select count(*) from notification_opt_outs where user_id = ?", owner.id()));
        getJson(PATH, other).andExpect(jsonPath("$[*].enabled", contains(true, true, true, true)));
        putSettings(other, Map.of("userId", owner.id(), "group", "GRADING", "enabled", true))
                .andExpect(status().isBadRequest());
        setEnabled(other, "SUPPORT", false).andExpect(jsonPath("$[*].enabled", contains(true, true, true, false)));
        getJson(PATH, owner).andExpect(jsonPath("$[*].enabled", contains(true, false, true, true)));

        setEnabled(owner, "GRADING", true).andExpect(jsonPath("$[*].enabled", contains(true, true, true, true)));
        assertEquals(0, count("select count(*) from notification_opt_outs where user_id = ?", owner.id()));
    }

    @Test
    void invalidGroupMissingFieldsAndNonBooleanValuesReturnBadRequest() throws Exception {
        var student = student(0);
        setEnabled(student, "UNKNOWN", false).andExpect(status().isBadRequest());
        putSettings(student, Map.of("group", 0, "enabled", true)).andExpect(status().isBadRequest());
        putSettings(student, Map.of("group", "GRADING", "enabled", "false")).andExpect(status().isBadRequest());
        putSettings(student, Map.of("group", "GRADING")).andExpect(status().isBadRequest());
    }

    @Test
    void disabledGradingStillCreatesExerciseNotificationAndOtherGroupsStillPush() throws Exception {
        var student = student(0);
        String endpoint = subscribe(student);
        long bank = bank(true);
        long attempt = insert("student_exercise_attempts", Map.of("user_id", student.id(), "bank_id", bank));
        jdbc.update("update student_exercise_attempts set submitted_at = current_timestamp where id = ?", attempt);
        setEnabled(student, "GRADING", false).andExpect(status().isOk());

        notifications.exerciseGraded(student.id(), attempt);

        getJson("/api/me/notifications", student).andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].type").value("EXERCISE_GRADED"));
        assertNoPush(endpoint);

        notifications.ticketReply(student.id(), 1, 1);
        Awaitility.await().atMost(Duration.ofSeconds(5)).until(() -> push.sentTo(endpoint).size() == 1);
    }

    @Test
    void streakBatchStillRecordsNotificationsForBothAccountsAndOnlyPushesToEnabledAccount() throws Exception {
        var muted = student(0);
        var enabled = student(0);
        String mutedEndpoint = subscribe(muted);
        String enabledEndpoint = subscribe(enabled);
        setEnabled(muted, "REMINDERS", false).andExpect(status().isOk());
        LocalDate yesterday = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).minusDays(1);
        jdbc.update("update user_profiles set streak_current = 3, last_active_date = ? where user_id in (?, ?)",
                yesterday, muted.id(), enabled.id());

        reminders.remindAll();

        for (var account : new Account[] {muted, enabled}) {
            getJson("/api/me/notifications", account).andExpect(jsonPath("$.data", hasSize(1)))
                    .andExpect(jsonPath("$.data[0].type").value("STREAK_REMINDER"));
        }
        Awaitility.await().atMost(Duration.ofSeconds(5)).until(() -> push.sentTo(enabledEndpoint).size() == 1);
        assertNoPush(mutedEndpoint);
    }

    /** #34: lô gửi hàng loạt trộn người bật/tắt: ai cũng có thông báo trong ứng dụng, chỉ người bật nhận push; nhóm khác không bị ảnh hưởng. */
    @Test
    void mixedBatchOnlyPushesToAccountsWithGroupEnabled() throws Exception {
        var muted = student(0);
        var on = student(0);
        String mutedEndpoint = subscribe(muted);
        String onEndpoint = subscribe(on);
        setEnabled(muted, "CLASS", false).andExpect(status().isOk());
        long session = System.nanoTime();

        notifications.sessionReminder(java.util.List.of(muted.id(), on.id()), session, 1_800_000_000_000L);

        for (var account : new Account[] {muted, on}) {
            getJson("/api/me/notifications", account).andExpect(jsonPath("$.data", hasSize(1)))
                    .andExpect(jsonPath("$.data[0].type").value("SESSION_REMINDER"));
        }
        Awaitility.await().atMost(Duration.ofSeconds(5)).until(() -> push.sentTo(onEndpoint).size() == 1);
        assertNoPush(mutedEndpoint);

        // tắt CLASS không chặn nhóm REMINDERS của cùng người
        notifications.assignmentNew(java.util.List.of(muted.id(), on.id()), 1, session);
        Awaitility.await().atMost(Duration.ofSeconds(5)).until(() -> push.sentTo(mutedEndpoint).size() == 1);
        Awaitility.await().atMost(Duration.ofSeconds(5)).until(() -> push.sentTo(onEndpoint).size() == 2);
    }

    /** #34: tắt của người này không chặn push của người khác cùng nhóm (lọc theo đúng user_id). */
    @Test
    void optOutOfOneAccountDoesNotMuteAnotherAccount() throws Exception {
        var muted = student(0);
        var other = student(0);
        subscribe(muted);
        String otherEndpoint = subscribe(other);
        setEnabled(muted, "SUPPORT", false).andExpect(status().isOk());

        notifications.ticketReply(other.id(), 1, 1);

        Awaitility.await().atMost(Duration.ofSeconds(5)).until(() -> push.sentTo(otherEndpoint).size() == 1);
    }

    /** #34: body sai kiểu (null, mảng, rỗng, JSON hỏng, tên nhóm sai chữ hoa) đều 400, không 500, không ghi gì. */
    @Test
    void malformedBodiesReturnBadRequest() throws Exception {
        var student = student(0);
        for (String raw : new String[] {"null", "[]", "", "{bad", "{\"group\":\"grading\",\"enabled\":false}",
                "{\"group\":\"GRADING\",\"enabled\":null}", "{\"group\":null,\"enabled\":false}"}) {
            send(put(PATH).contentType(MediaType.APPLICATION_JSON).content(raw), student.accessToken())
                    .andExpect(status().isBadRequest());
        }
        assertEquals(0, count("select count(*) from notification_opt_outs where user_id = ?", student.id()));
    }

    private ResultActions setEnabled(Account account, String group, boolean enabled) throws Exception {
        return putSettings(account, Map.of("group", group, "enabled", enabled));
    }

    private ResultActions putSettings(Account account, Object body) throws Exception {
        var req = put(PATH).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        return account == null ? mvc.perform(req) : send(req, account.accessToken());
    }

    private String subscribe(Account account) throws Exception {
        String endpoint = "https://fcm.googleapis.com/fcm/send/" + UUID.randomUUID();
        postJson("/api/me/push-subscriptions", account,
                Map.of("endpoint", endpoint, "keys", Map.of("p256dh", "BKey", "auth", "aSecret")))
                .andExpect(status().isCreated());
        return endpoint;
    }

    private void assertNoPush(String endpoint) {
        Awaitility.await().during(Duration.ofMillis(300)).atMost(Duration.ofSeconds(3))
                .until(() -> push.sentTo(endpoint).isEmpty());
    }
}
