package com.pps.smartenglish.commerce;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.support.ApiTestBase;
import com.pps.smartenglish.shared.web.EmailMask;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** API phục vụ màn Gói bán (FR-COM-07) và Link kích hoạt (FR-COM-04) trên web quản trị. */
class AdminCommerceScreensTest extends ApiTestBase {

    private static final String PASSWORD = "Password123!";

    private long insert(String table, Map<String, Object> cols) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(cols.keySet().toArray(String[]::new)).executeAndReturnKey(cols).longValue();
    }

    private long course(String title, int quota) {
        long c = insert("courses", Map.of("slug", "scr-" + UUID.randomUUID(), "title", title, "status", "DRAFT"));
        jdbc.update("update courses set ai_period = 'MONTH', ai_period_quota = ? where id = ?", quota, c);
        return c;
    }

    private long level(long courseId, String title, int sort) {
        return insert("course_levels", Map.of("course_id", courseId, "code", "L" + sort, "title", title, "status", "DRAFT",
                "sort_order", sort));
    }

    private long product(long levelId, int days) {
        var cols = new HashMap<String, Object>(Map.of("type", "LEVEL", "name", "SP " + UUID.randomUUID(), "price_vnd", 1000L,
                "status", "ACTIVE", "access_days", days));
        long id = insert("products", cols);
        jdbc.update("insert into product_levels (product_id, level_id) values (?, ?)", id, levelId);
        return id;
    }

    private Account admin() throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", u.id());
        return login(u.email(), PASSWORD);
    }

    private Account student() throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("update users set email_verified_at = CURRENT_TIMESTAMP where id = ?", u.id());
        return u;
    }

    private String newLink(Account admin, long productId, int maxUses) throws Exception {
        var body = Map.of("productId", productId, "maxUses", maxUses, "expiresAt", Instant.now().plus(Duration.ofDays(3)).toString(),
                "note", "Đợt khai giảng");
        String res = send(MockMvcRequestBuilders.post("/api/admin/activation-links").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)), admin.accessToken()).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(res).get("url").asText();
    }

    private long linkId(String url) {
        String token = url.substring(url.lastIndexOf('/') + 1);
        return jdbc.queryForObject("select id from activation_links where token_hash = ?", Long.class,
                com.pps.smartenglish.auth.service.TokenUtil.hash(token));
    }

    private ResultActions redeem(String url, Account u) throws Exception {
        return send(MockMvcRequestBuilders.post("/api/activation-links/" + url.substring(url.lastIndexOf('/') + 1) + "/redeem"),
                u.accessToken());
    }

    @Test
    void levelOptionsListDraftLevelsWithCoursePeriodicAiQuota() throws Exception {
        var admin = admin();
        String title = "Khóa màn gói " + UUID.randomUUID();
        long c = course(title, 35);
        long second = level(c, "Level hai", 2);
        long first = level(c, "Level một", 1);

        send(get("/api/admin/products/level-options"), admin.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.courseTitle=='" + title + "')]", hasSize(2)))
                .andExpect(jsonPath("$[?(@.levelId==" + first + ")].levelTitle").value("Level một"))
                .andExpect(jsonPath("$[?(@.levelId==" + first + ")].levelStatus").value("DRAFT"))
                .andExpect(jsonPath("$[?(@.levelId==" + first + ")].aiPeriod").value("MONTH"))
                .andExpect(jsonPath("$[?(@.levelId==" + first + ")].aiPeriodQuota").value(35))
                .andExpect(jsonPath("$[?(@.levelId==" + second + ")].courseId").value((int) c));

        // thứ tự level trong cùng khóa theo sort_order
        String body = send(get("/api/admin/products/level-options"), admin.accessToken()).andReturn().getResponse().getContentAsString();
        org.junit.jupiter.api.Assertions.assertTrue(body.indexOf("\"levelId\":" + first + ",") < body.indexOf("\"levelId\":" + second + ","));
    }

    @Test
    void levelOptionsAndProductListNeedProductManage() throws Exception {
        var s = student();
        send(get("/api/admin/products/level-options"), s.accessToken()).andExpect(status().isForbidden());
        send(get("/api/admin/products"), s.accessToken()).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/products/level-options")).andExpect(status().isUnauthorized());
    }

    @Test
    void productListMarksProductsUsedByLinkAsInUse() throws Exception {
        var admin = admin();
        long lv = level(course("Khóa dùng", 20), "Level", 1);
        long used = product(lv, 30);
        long fresh = product(lv, 60);
        newLink(admin, used, 1);

        send(get("/api/admin/products"), admin.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id==" + used + ")].inUse").value(true))
                .andExpect(jsonPath("$[?(@.id==" + fresh + ")].inUse").value(false));

        // gói đang dùng vẫn đổi được giá, phản hồi giữ cờ inUse
        send(MockMvcRequestBuilders.patch("/api/admin/products/" + used).contentType(MediaType.APPLICATION_JSON)
                .content("{\"priceVnd\":2000}"), admin.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$.priceVnd").value(2000)).andExpect(jsonPath("$.inUse").value(true));
        send(MockMvcRequestBuilders.patch("/api/admin/products/" + used).contentType(MediaType.APPLICATION_JSON)
                .content("{\"accessDays\":45}"), admin.accessToken()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("product_in_use"));
    }

    @Test
    void linkDetailAndRedemptionsShowWhoUsedTheLinkWithoutToken() throws Exception {
        var admin = admin();
        long lv = level(course("Khóa link", 20), "Level", 1);
        long p = product(lv, 30);
        String url = newLink(admin, p, 5);
        long id = linkId(url);
        String token = url.substring(url.lastIndexOf('/') + 1);

        var a = student();
        var b = student();
        redeem(url, a).andExpect(status().isOk());
        redeem(url, b).andExpect(status().isOk());

        send(get("/api/admin/activation-links/" + id), admin.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$.usedCount").value(2)).andExpect(jsonPath("$.maxUses").value(5))
                .andExpect(jsonPath("$.note").value("Đợt khai giảng")).andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(content().string(not(containsString(token))));

        // mới nhất trước, phân trang theo con trỏ
        String first = send(get("/api/admin/activation-links/" + id + "/redemptions?limit=1"), admin.accessToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].email").value(EmailMask.mask(b.email())))
                .andExpect(jsonPath("$.data[0].userId").value((int) b.id()))
                .andExpect(jsonPath("$.data[0].redeemedAt").isNotEmpty())
                .andExpect(jsonPath("$.nextCursor").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        String cursor = json.readTree(first).get("nextCursor").asText();
        send(get("/api/admin/activation-links/" + id + "/redemptions?limit=1&cursor=" + cursor), admin.accessToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].email").value(EmailMask.mask(a.email())))
                .andExpect(jsonPath("$.nextCursor").value(nullValue()));
    }

    @Test
    void linkDetailRejectsUnknownIdAndNonAdmins() throws Exception {
        var admin = admin();
        var s = student();
        send(get("/api/admin/activation-links/999999999"), admin.accessToken()).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("activation_link_not_found"));
        send(get("/api/admin/activation-links/999999999/redemptions"), admin.accessToken()).andExpect(status().isNotFound());
        send(get("/api/admin/activation-links/abc"), admin.accessToken()).andExpect(status().isNotFound());
        send(get("/api/admin/activation-links/1"), s.accessToken()).andExpect(status().isForbidden());
        send(get("/api/admin/activation-links/1/redemptions"), s.accessToken()).andExpect(status().isForbidden());
    }

    @Test
    void linkProductOptionsListOnlyActiveProductsForActivationManagers() throws Exception {
        var admin = admin();
        long lv = level(course("Khóa link", 5), "L1", 1);
        long active = product(lv, 30);
        long inactive = product(lv, 60);
        jdbc.update("update products set status = 'INACTIVE' where id = ?", inactive);
        String body = send(get("/api/admin/activation-links/product-options"), admin.accessToken()).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        var ids = new java.util.ArrayList<Long>();
        json.readTree(body).forEach(n -> ids.add(n.get("id").asLong()));
        org.assertj.core.api.Assertions.assertThat(ids).contains(active).doesNotContain(inactive);
        send(get("/api/admin/activation-links/product-options"), student().accessToken()).andExpect(status().isForbidden());
    }
}
