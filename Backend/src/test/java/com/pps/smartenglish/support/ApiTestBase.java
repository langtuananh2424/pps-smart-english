package com.pps.smartenglish.support;

import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.shared.mail.EmailSender;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * Redis luôn "chết" trong test (kiểm chứng đường fallback bộ nhớ); mailer là mock để lấy token từ link.
 * Mỗi test dùng email và IP riêng vì DB và bộ đếm dùng chung giữa các test.
 */
@SpringBootTest
@Import({FakeStorageConfig.class, PostCommitWaitConfig.class})
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class ApiTestBase {

    public record Account(String email, long id, String accessToken, String refreshToken) {}

    @Autowired protected MockMvc mvc;
    @Autowired protected ObjectMapper json;
    @Autowired protected JdbcTemplate jdbc;
    @MockitoBean protected StringRedisTemplate redis;
    @MockitoBean protected EmailSender sender;

    @Autowired private org.springframework.context.ApplicationContext context;

    /** Unit mở được ghi ở luồng nền: chờ (có hạn) cho mọi việc đã giao chạy xong. */
    protected void awaitUnitOpenings() {
        var pool = (com.pps.smartenglish.shared.config.BoundedTasks) org.springframework.test.util.ReflectionTestUtils
                .getField(context.getBean("unitTasks"), "tasks");
        if (!pool.awaitIdle(java.time.Duration.ofSeconds(10))) {
            throw new AssertionError("Ghi unit mở chưa xong sau 10 giây");
        }
    }

    /** XP, thông báo chạy nền: sau khi phát sự kiện ngoài request (publisher, worker AI) thì chờ (có hạn). */
    protected void awaitPostCommit() {
        if (!context.getBean(com.pps.smartenglish.shared.config.PostCommitTasks.class).awaitIdle(java.time.Duration.ofSeconds(10))) {
            throw new AssertionError("Việc sau commit chưa xong sau 10 giây");
        }
    }

    /** AfterCommit giữ bean trong biến static: nhiều context cache trong một JVM thì trỏ lại về context của test đang chạy. */
    @BeforeEach
    void bindAfterCommit() throws ClassNotFoundException {
        org.springframework.test.util.ReflectionTestUtils.setField(Class.forName("com.pps.smartenglish.classroom.service.AfterCommit"),
                "tasks", context.getBean(com.pps.smartenglish.shared.config.PostCommitTasks.class));
    }

    @BeforeEach
    void redisDown() {
        when(redis.opsForValue()).thenThrow(new RedisConnectionFailureException("down"));
        when(redis.delete(Mockito.anyString())).thenThrow(new RedisConnectionFailureException("down"));
    }

    /** Tham số json: PostgreSQL cần ép chuỗi về jsonb. */
    protected String jsonParam() {
        return "cast(? as jsonb)";
    }

    protected static String newEmail() {
        return "user-" + UUID.randomUUID() + "@example.com";
    }

    protected static String newUsername() {
        return "u_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
    }

    /** Tên đăng nhập suy ra cố định từ email để test cũ vẫn đăng ký theo email (D-208: tên đăng nhập bắt buộc). */
    protected static String usernameFor(String email) {
        String local = email.strip().toLowerCase(java.util.Locale.ROOT);
        local = local.contains("@") ? local.substring(0, local.indexOf('@')) : local;
        String u = local.replaceAll("[^a-z0-9._]", "_").replaceAll("^[._]+", "");
        if (u.length() < 3) {
            u = "u" + u + "__";
        }
        return u.length() > 30 ? u.substring(0, 30) : u;
    }

    protected static String newIp() {
        var r = java.util.concurrent.ThreadLocalRandom.current();
        return "10." + r.nextInt(256) + "." + r.nextInt(256) + "." + r.nextInt(1, 255);
    }

    protected ResultActions post(String url, Object body, String ip, Cookie... cookies) throws Exception {
        MockHttpServletRequestBuilder req = MockMvcRequestBuilders.post(url)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)).header("X-Real-IP", ip);
        if (cookies.length > 0) {
            req.cookie(cookies);
        }
        return mvc.perform(req);
    }

    protected ResultActions send(MockHttpServletRequestBuilder req, String accessToken) throws Exception {
        return mvc.perform(req.header("Authorization", "Bearer " + accessToken));
    }

    protected Account register(String email, String password) throws Exception {
        var res = post("/api/auth/register", java.util.Map.of("username", usernameFor(email), "email", email, "password", password, "displayName", "Học viên", "dateOfBirth", "2000-01-01", "termsAccepted", true),
                newIp()).andReturn().getResponse();
        return account(email, res.getStatus(), res.getContentAsString(), res.getCookie("refresh_token"));
    }

    protected Account login(String email, String password) throws Exception {
        var res = post("/api/auth/login", java.util.Map.of("identifier", email, "password", password), newIp())
                .andReturn().getResponse();
        return account(email, res.getStatus(), res.getContentAsString(), res.getCookie("refresh_token"));
    }

    private Account account(String email, int status, String body, Cookie cookie) throws Exception {
        if (status >= 300) {
            throw new AssertionError("Đăng nhập/đăng ký thất bại " + status + ": " + body);
        }
        JsonNode n = json.readTree(body);
        return new Account(email, n.at("/user/id").asLong(), n.get("accessToken").asText(), cookie.getValue());
    }

    /** Token trong link của thư xác thực gần nhất gửi tới email. */
    protected String verificationTokenFor(String email) {
        return lastToken(email, "/verify-email?token=");
    }

    /** Thư đặt lại gửi bất đồng bộ nên chờ tối đa 2 giây. */
    protected String resetTokenFor(String email) {
        return lastToken(email, "/reset-password?token=");
    }

    private String lastToken(String email, String linkPart) {
        var captor = ArgumentCaptor.forClass(String.class);
        Mockito.verify(sender, Mockito.timeout(2000).atLeastOnce())
                .send(Mockito.eq(email), Mockito.anyString(), Mockito.contains(linkPart));
        Mockito.verify(sender, Mockito.atLeastOnce()).send(Mockito.eq(email), Mockito.anyString(), captor.capture());
        String body = captor.getAllValues().stream().filter(t -> t.contains(linkPart)).reduce((a, b) -> b).orElseThrow();
        var m = java.util.regex.Pattern.compile("token=([A-Za-z0-9_-]+)").matcher(body);
        m.find();
        return m.group(1);
    }

    /** PostgreSQL JDBC không nhận OffsetDateTime qua SimpleJdbcInsert: đổi sang Timestamp. */
    protected static java.util.Map<String, Object> pg(java.util.Map<String, Object> cols) {
        var out = new java.util.HashMap<String, Object>(cols);
        out.replaceAll((k, v) -> v instanceof java.time.OffsetDateTime t ? java.sql.Timestamp.from(t.toInstant()) : v);
        return out;
    }

    protected int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    protected void expireTokens(String table, long userId) {
        jdbc.update("update " + table + " set expires_at = ? where user_id = ?",
                java.time.OffsetDateTime.parse("2000-01-01T00:00:00Z"), userId);
    }
}
