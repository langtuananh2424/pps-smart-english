package com.pps.smartenglish.catalog;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.support.ApiTestBase;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** D-228 (danh mục khóa) và kỹ năng của khóa (D-247): CMS, khóa học, danh mục công khai. */
class CourseCategoryTest extends ApiTestBase {

    private static final String PASSWORD = "Password123!";
    private static final String CATS = "/api/admin/cms/course-categories";
    private static final String COURSES = "/api/admin/cms/courses";

    private Account admin;

    @BeforeEach
    void setUp() throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", u.id());
        admin = login(u.email(), PASSWORD);
    }

    private ResultActions postJson(String url, Object body, Account a) throws Exception {
        return send(MockMvcRequestBuilders.post(url).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)),
                a.accessToken());
    }

    private ResultActions patchJson(String url, Object body, Account a) throws Exception {
        return send(patch(url).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)), a.accessToken());
    }

    private JsonNode body(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private long category(String name, int order) throws Exception {
        return body(postJson(CATS, Map.of("name", name, "sortOrder", order), admin).andExpect(status().isCreated())).get("id").asLong();
    }

    private static String unique(String prefix) {
        return prefix + " " + UUID.randomUUID().toString().substring(0, 8);
    }

    @Test
    void migrationSeedsTheThreeExampleCategories() {
        List<String> names = jdbc.queryForList("select name from course_categories order by sort_order, id", String.class);
        assertEquals(List.of("Toàn diện", "Theo kỹ năng", "Bổ trợ"), names.subList(0, 3));
    }

    @Test
    void adminCreatesRenamesReordersAndDeletesUnusedCategory() throws Exception {
        String name = unique("Luyện thi");
        long id = category(name, 40);
        send(get(CATS), admin.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + id + ")].name").value(name))
                .andExpect(jsonPath("$[?(@.id == " + id + ")].courseCount").value(0));

        String renamed = unique("Đổi tên");
        patchJson(CATS + "/" + id, Map.of("name", "  " + renamed + " ", "sortOrder", 41), admin).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value(renamed)).andExpect(jsonPath("$.sortOrder").value(41));

        send(delete(CATS + "/" + id), admin.accessToken()).andExpect(status().isNoContent());
        assertEquals(0, count("select count(*) from course_categories where id = ?", id));
        assertEquals(3, count("select count(*) from audit_logs where target_type = 'COURSE_CATEGORY' and target_id = ?",
                String.valueOf(id)));
        send(delete(CATS + "/" + id), admin.accessToken()).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("category_not_found"));
    }

    @Test
    void namesAreUniqueIgnoringCaseAndValidated() throws Exception {
        String name = unique("Trùng");
        long id = category(name, 42);
        postJson(CATS, Map.of("name", name.toUpperCase()), admin).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("category_name_taken"));
        long other = category(unique("Khác"), 43);
        patchJson(CATS + "/" + other, Map.of("name", name), admin).andExpect(status().isConflict());
        patchJson(CATS + "/" + id, Map.of("name", name), admin).andExpect(status().isOk()); // đổi về chính tên mình
        postJson(CATS, Map.of("name", "  "), admin).andExpect(status().isBadRequest());
        postJson(CATS, Map.of("name", "x".repeat(61)), admin).andExpect(status().isBadRequest());
        postJson(CATS, Map.of("name", unique("Âm"), "sortOrder", -1), admin).andExpect(status().isBadRequest());
        patchJson(CATS + "/" + id, Map.of("name", " "), admin).andExpect(status().isBadRequest());
        send(get(CATS + "/abc"), admin.accessToken()).andExpect(status().is4xxClientError());
    }

    @Test
    void categoryInUseCannotBeDeletedAndCourseCanMove() throws Exception {
        long used = category(unique("Đang dùng"), 44);
        long target = category(unique("Đích"), 45);
        var c = body(postJson(COURSES, Map.of("slug", "cat-" + UUID.randomUUID(), "title", "Khóa A", "categoryId", used), admin)
                .andExpect(status().isCreated()).andExpect(jsonPath("$.categoryId").value(used)));
        long course = c.get("id").asLong();

        send(delete(CATS + "/" + used), admin.accessToken()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("category_in_use"));
        send(get(CATS), admin.accessToken()).andExpect(jsonPath("$[?(@.id == " + used + ")].courseCount").value(1));

        patchJson(COURSES + "/" + course, Map.of("categoryId", target), admin).andExpect(status().isOk())
                .andExpect(jsonPath("$.categoryId").value(target)).andExpect(jsonPath("$.categoryName").exists());
        send(delete(CATS + "/" + used), admin.accessToken()).andExpect(status().isNoContent());

        patchJson(COURSES + "/" + course, Map.of("categoryId", 987654321L), admin).andExpect(status().isBadRequest());
        postJson(COURSES, Map.of("slug", "cat-" + UUID.randomUUID(), "title", "B", "categoryId", 987654321L), admin)
                .andExpect(status().isBadRequest());
    }

    @Test
    void newCourseWithoutCategoryGoesToTheFirstCategoryAndSkillsAreSaved() throws Exception {
        long first = jdbc.queryForObject("select id from course_categories order by sort_order, id limit 1", Long.class);
        var body = new HashMap<String, Object>(Map.of("slug", "skill-" + UUID.randomUUID(), "title", "Luyện Nghe"));
        body.put("skills", List.of("LISTENING", "READING"));
        long course = body(postJson(COURSES, body, admin).andExpect(status().isCreated())
                .andExpect(jsonPath("$.categoryId").value(first))
                .andExpect(jsonPath("$.skills", hasSize(2)))).get("id").asLong();

        patchJson(COURSES + "/" + course, Map.of("skills", List.of("SPEAKING")), admin).andExpect(status().isOk())
                .andExpect(jsonPath("$.skills", hasSize(1))).andExpect(jsonPath("$.skills[0]").value("SPEAKING"));
        patchJson(COURSES + "/" + course, Map.of("title", "Giữ kỹ năng"), admin).andExpect(jsonPath("$.skills[0]").value("SPEAKING"));
        patchJson(COURSES + "/" + course, Map.of("skills", List.of()), admin).andExpect(jsonPath("$.skills", hasSize(0)));
        patchJson(COURSES + "/" + course, Map.of("skills", List.of("COOKING")), admin).andExpect(status().isBadRequest());
        assertEquals(0, count("select count(*) from course_skills where course_id = ?", course));

        // xóa khóa kéo theo kỹ năng (ON DELETE CASCADE)
        patchJson(COURSES + "/" + course, Map.of("skills", List.of("WRITING")), admin).andExpect(status().isOk());
        send(delete(COURSES + "/" + course), admin.accessToken()).andExpect(status().isNoContent());
        assertEquals(0, count("select count(*) from course_skills where course_id = ?", course));
    }

    @Test
    void publicCatalogShowsCategoryAndSkills() throws Exception {
        String name = unique("Công khai");
        long cat = category(name, 46);
        String slug = "pub-" + UUID.randomUUID();
        long course = new org.springframework.jdbc.core.simple.SimpleJdbcInsert(jdbc).withTableName("courses")
                .usingGeneratedKeyColumns("id").usingColumns("slug", "title", "status", "target_type", "category_id")
                .executeAndReturnKey(Map.of("slug", slug, "title", "Pub", "status", "PUBLISHED", "target_type", "IELTS",
                        "category_id", cat)).longValue();
        jdbc.update("insert into course_skills (course_id, skill) values (?, 'READING')", course);

        mvc.perform(get("/api/catalog/courses")).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.slug == '" + slug + "')].category.name").value(name))
                .andExpect(jsonPath("$[?(@.slug == '" + slug + "')].category.sortOrder").value(46))
                .andExpect(jsonPath("$[?(@.slug == '" + slug + "')].skills[0]").value("READING"));
        send(get(COURSES + "/" + course), admin.accessToken()).andExpect(jsonPath("$.course.categoryName").value(name))
                .andExpect(jsonPath("$.course.skills", hasItem("READING")));
    }

    @Test
    void onlyCmsStaffManageCategories() throws Exception {
        var learner = register(newEmail(), PASSWORD);
        send(get(CATS), learner.accessToken()).andExpect(status().isForbidden());
        postJson(CATS, Map.of("name", unique("Học viên")), learner).andExpect(status().isForbidden());
        mvc.perform(get(CATS)).andExpect(status().isUnauthorized());
    }
}
