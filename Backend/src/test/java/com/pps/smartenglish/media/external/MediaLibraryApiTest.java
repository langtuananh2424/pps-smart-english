package com.pps.smartenglish.media.external;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.media.config.MediaProperties;
import com.pps.smartenglish.support.ApiTestBase;
import com.pps.smartenglish.support.FakeStorageConfig.FakeStorage;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.InetAddress;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * PR 7d (bulk-import-spec mục 5, D-204 Q1): API thư viện media (liệt kê, tìm, phân trang, quyền, tên file gốc) và dán link ngoài
 * (YouTube lưu link; ảnh, audio tải về một lần; MIME thật; chặn SSRF). Link ngoài trỏ vào máy chủ giả cục bộ qua tên "cdn.test".
 */
@Import(MediaLibraryApiTest.LocalFetcherConfig.class)
class MediaLibraryApiTest extends ApiTestBase {

    private static final String PASSWORD = "Password123!";
    private static final String MEDIA = "/api/admin/cms/media";
    private static final InetAddress LOOPBACK = InetAddress.getLoopbackAddress();
    private static final LocalServer SERVER = start();

    private static LocalServer start() {
        try {
            return new LocalServer();
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Fetcher thật trừ hai điểm: cho phép http cổng bất kỳ và tên "cdn.test" trỏ về máy chủ giả ở 127.0.0.1. */
    @TestConfiguration
    static class LocalFetcherConfig {
        @Bean
        @Primary
        ExternalFetcher localFetcher(MediaProperties props) {
            return new ExternalFetcher(props.external(),
                    host -> "cdn.test".equals(host) ? new InetAddress[] {LOOPBACK} : InetAddress.getAllByName(host),
                    a -> !a.equals(LOOPBACK) && AddressGuard.isBlocked(a), true);
        }
    }

    @AfterAll
    static void stopServer() {
        SERVER.close();
    }

    @Autowired FakeStorage storage;

    private Account withRole(String role) throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = ?", u.id(), role);
        return login(u.email(), PASSWORD);
    }

    private ResultActions call(MockHttpServletRequestBuilder req, Account a, Object body) throws Exception {
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return send(req, a == null ? null : a.accessToken());
    }

    private JsonNode body(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private long asset(String kind, String status, String name) {
        long user = jdbc.queryForObject("select min(id) from users", Long.class);
        Map<String, Object> cols = new LinkedHashMap<>(Map.of("kind", kind, "status", status, "uploaded_by", user, "original_name", name));
        if ("YOUTUBE".equals(kind)) {
            cols.put("youtube_id", "dQw4w9WgXcQ");
        } else {
            cols.put("storage_key", "media/" + UUID.randomUUID());
            cols.put("mime", "IMAGE".equals(kind) ? "image/webp" : "AUDIO".equals(kind) ? "audio/mpeg" : "video/mp4");
            cols.put("size_bytes", 1000L);
        }
        return new SimpleJdbcInsert(jdbc).withTableName("media_assets").usingGeneratedKeyColumns("id")
                .usingColumns(cols.keySet().toArray(String[]::new)).executeAndReturnKey(cols).longValue();
    }

    private JsonNode list(Account a, String query) throws Exception {
        return body(call(MockMvcRequestBuilders.get(MEDIA + "?" + query), a, null).andExpect(status().isOk()));
    }

    private static List<Long> ids(JsonNode page) {
        List<Long> out = new ArrayList<>();
        page.get("data").forEach(n -> out.add(n.get("id").asLong()));
        return out;
    }

    private static String q(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static byte[] png(int w, int h) throws Exception {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }

    private ResultActions external(Account a, Map<String, Object> req) throws Exception {
        return call(MockMvcRequestBuilders.post(MEDIA + "/external"), a, req);
    }

    private int countBySource(String url) {
        return count("select count(*) from media_assets where source_url = ?", url);
    }

    // ---- thư viện ----

    @Test
    void listsOnlyReadyMediaNewestFirstWithKindAndNameSearch() throws Exception {
        var admin = withRole("ADMIN");
        String tag = "lib" + UUID.randomUUID().toString().substring(0, 8);
        long image = asset("IMAGE", "READY", tag + "-anh.png");
        long audio = asset("AUDIO", "READY", tag.toUpperCase() + "-nghe.mp3");
        long video = asset("VIDEO", "READY", tag + "-xem.mp4");
        asset("IMAGE", "PENDING", tag + "-dang-tai.png");
        long yt = asset("YOUTUBE", "READY", tag + " youtube");

        var all = list(admin, "q=" + tag);
        assertEquals(List.of(yt, video, audio, image), ids(all), all::toString);
        var first = all.get("data").get(3);
        assertEquals("M" + image, first.get("code").asText());
        assertEquals("IMAGE", first.get("kind").asText());
        assertEquals(tag + "-anh.png", first.get("originalName").asText());
        assertTrue(first.get("url").asText().startsWith("http://fake-storage/media/"));
        var ytItem = all.get("data").get(0);
        assertTrue(ytItem.get("url").isNull());
        assertEquals("dQw4w9WgXcQ", ytItem.get("youtubeId").asText());

        assertEquals(List.of(audio), ids(list(admin, "kind=AUDIO&q=" + tag)));
        assertEquals(List.of(image), ids(list(admin, "kind=image&q=" + tag)), "kind không phân biệt hoa thường");
        assertEquals(List.of(yt), ids(list(admin, "kind=YOUTUBE&q=" + tag)));
        assertEquals(List.of(), ids(list(admin, "q=" + q(tag + "%"))), "ký tự % trong từ khóa là chữ thường, không phải ký tự đại diện");
        assertEquals(List.of(), ids(list(admin, "q=" + q(tag.substring(0, 3) + "_" + tag.substring(4)))), "_ cũng vậy");
    }

    @Test
    void searchesByMediaCodeAndPagesWithCursor() throws Exception {
        var admin = withRole("ADMIN");
        String tag = "pg" + UUID.randomUUID().toString().substring(0, 8);
        long a = asset("IMAGE", "READY", tag + "-1.png");
        long b = asset("IMAGE", "READY", tag + "-2.png");
        long c = asset("AUDIO", "READY", tag + "-3.mp3");

        assertEquals(List.of(b), ids(list(admin, "q=M" + b)));
        assertEquals(List.of(b), ids(list(admin, "q=m" + b)));
        assertTrue(ids(list(admin, "q=" + b)).contains(b));

        var p1 = list(admin, "q=" + tag + "&limit=2");
        assertEquals(List.of(c, b), ids(p1));
        String cursor = p1.get("nextCursor").asText();
        var p2 = list(admin, "q=" + tag + "&limit=2&cursor=" + cursor);
        assertEquals(List.of(a), ids(p2));
        assertTrue(p2.get("nextCursor").isNull());

        // D-223: theo số trang, có tổng
        var n2 = list(admin, "q=" + tag + "&limit=2&page=2");
        assertEquals(List.of(a), ids(n2));
        assertEquals(3, n2.get("total").asInt());
        assertEquals(2, list(admin, "kind=IMAGE&q=" + tag + "&page=1").get("total").asInt());
        call(MockMvcRequestBuilders.get(MEDIA + "?page=0"), admin, null).andExpect(status().isBadRequest());
    }

    @Test
    void rejectsBadFiltersAndRequiresCmsPermission() throws Exception {
        var admin = withRole("ADMIN");
        call(MockMvcRequestBuilders.get(MEDIA + "?kind=PDF"), admin, null).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("validation_failed"));
        call(MockMvcRequestBuilders.get(MEDIA + "?limit=abc"), admin, null).andExpect(status().isBadRequest());
        call(MockMvcRequestBuilders.get(MEDIA + "?cursor=%%%"), admin, null).andExpect(status().isBadRequest());
        call(MockMvcRequestBuilders.get(MEDIA + "?q=" + "a".repeat(201)), admin, null).andExpect(status().isBadRequest());

        var student = login(register(newEmail(), PASSWORD).email(), PASSWORD);
        call(MockMvcRequestBuilders.get(MEDIA), student, null).andExpect(status().isForbidden());
        external(student, Map.of("url", "https://youtu.be/dQw4w9WgXcQ")).andExpect(status().isForbidden());
        call(MockMvcRequestBuilders.get(MEDIA), null, null).andExpect(status().isUnauthorized());
        external(null, Map.of("url", "https://youtu.be/dQw4w9WgXcQ")).andExpect(status().isUnauthorized());
    }

    @Test
    void uploadKeepsTheCleanedOriginalFileName() throws Exception {
        var admin = withRole("ADMIN");
        long img = body(call(MockMvcRequestBuilders.post(MEDIA + "/images"), admin, Map.of("contentType", "image/png", "fileName", "C:\\fakepath\\Ảnh  bìa\u0007.png"))
                .andExpect(status().isCreated())).get("assetId").asLong();
        assertEquals("Ảnh bìa .png", jdbc.queryForObject("select original_name from media_assets where id = ?", String.class, img));
        long audio = body(call(MockMvcRequestBuilders.post(MEDIA + "/audio"), admin, Map.of("contentType", "audio/mpeg", "fileName", "part1/nghe.mp3"))
                .andExpect(status().isCreated())).get("assetId").asLong();
        assertEquals("nghe.mp3", jdbc.queryForObject("select original_name from media_assets where id = ?", String.class, audio));
        long noName = body(call(MockMvcRequestBuilders.post(MEDIA + "/video"), admin, Map.of("contentType", "video/mp4")).andExpect(status().isCreated()))
                .get("assetId").asLong();
        assertEquals(null, jdbc.queryForObject("select original_name from media_assets where id = ?", String.class, noName));
    }

    // ---- link ngoài ----

    @Test
    void youtubeLinkIsStoredAsLinkAndGetsACode() throws Exception {
        var admin = withRole("ADMIN");
        var item = body(external(admin, Map.of("url", "https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=10", "durationSec", 212))
                .andExpect(status().isCreated()));
        long id = item.get("id").asLong();
        assertEquals("M" + id, item.get("code").asText());
        assertEquals("YOUTUBE", item.get("kind").asText());
        assertEquals("dQw4w9WgXcQ", item.get("youtubeId").asText());
        assertEquals(212_000, item.get("durationMs").asInt());
        assertEquals("YouTube dQw4w9WgXcQ", item.get("originalName").asText());
        assertTrue(item.get("url").isNull());
        assertEquals(List.of(id), ids(list(admin, "kind=YOUTUBE&q=M" + id)));

        var named = body(external(admin, Map.of("url", "https://youtu.be/dQw4w9WgXcQ", "name", "Bài giảng 1")).andExpect(status().isCreated()));
        assertEquals("Bài giảng 1", named.get("originalName").asText());
        assertTrue(named.get("durationMs").isNull());

        external(admin, Map.of("url", "https://www.youtube.com/watch?v=short")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("validation_failed"));
        external(admin, Map.of("url", "https://youtu.be/dQw4w9WgXcQ", "durationSec", 0)).andExpect(status().isBadRequest());
    }

    @Test
    void externalImageIsDownloadedOnceAndConvertedToWebp() throws Exception {
        var admin = withRole("ADMIN");
        String dir = "/files/" + UUID.randomUUID() + "/";
        SERVER.bytes(dir, "application/octet-stream", png(2400, 1200)); // Content-Type sai nhưng chữ ký PNG thật
        String url = SERVER.url("cdn.test", dir + "anh%20mau.png");
        var item = body(external(admin, Map.of("url", url)).andExpect(status().isCreated()));
        assertEquals("IMAGE", item.get("kind").asText());
        assertEquals("image/webp", item.get("mime").asText());
        assertEquals(1600, item.get("width").asInt());
        assertEquals("anh mau.png", item.get("originalName").asText());
        assertEquals(url, item.get("sourceUrl").asText());
        String key = jdbc.queryForObject("select storage_key from media_assets where id = ?", String.class, item.get("id").asLong());
        assertTrue(key.startsWith("media/images/") && key.endsWith(".webp"));
        assertEquals("image/webp", storage.objects.get(key).contentType());
        assertEquals("READY", jdbc.queryForObject("select status from media_assets where id = ?", String.class, item.get("id").asLong()));
    }

    @Test
    void externalAudioIsStoredAsIs() throws Exception {
        var admin = withRole("ADMIN");
        byte[] mp3 = {'I', 'D', '3', 4, 0, 0, 0, 0, 0, 0, 1, 2, 3};
        String path = "/a/" + UUID.randomUUID() + ".mp3";
        SERVER.bytes(path, "audio/mpeg", mp3);
        var item = body(external(admin, Map.of("url", SERVER.url("cdn.test", path), "name", "Part 1")).andExpect(status().isCreated()));
        assertEquals("AUDIO", item.get("kind").asText());
        assertEquals("audio/mpeg", item.get("mime").asText());
        assertEquals("Part 1", item.get("originalName").asText());
        String key = jdbc.queryForObject("select storage_key from media_assets where id = ?", String.class, item.get("id").asLong());
        assertArrayEquals(mp3, storage.objects.get(key).data());
    }

    @Test
    void contentThatIsNotARealImageOrAudioIsRejected() throws Exception {
        var admin = withRole("ADMIN");
        String html = "/fake/" + UUID.randomUUID() + ".png";
        SERVER.bytes(html, "image/png", "<html><body>not an image</body></html>".getBytes(StandardCharsets.UTF_8));
        external(admin, Map.of("url", SERVER.url("cdn.test", html))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("external_type_unsupported"));
        assertEquals(0, countBySource(SERVER.url("cdn.test", html)));

        String heic = "/fake/" + UUID.randomUUID() + ".heic";
        SERVER.bytes(heic, "audio/mp4", new byte[] {0, 0, 0, 24, 'f', 't', 'y', 'p', 'h', 'e', 'i', 'c', 0, 0, 0, 0});
        external(admin, Map.of("url", SERVER.url("cdn.test", heic))).andExpect(jsonPath("$.error.code").value("external_type_unsupported"));

        String broken = "/fake/" + UUID.randomUUID() + ".png";
        SERVER.bytes(broken, "image/png", new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3});
        external(admin, Map.of("url", SERVER.url("cdn.test", broken))).andExpect(jsonPath("$.error.code").value("image_invalid"));

        external(admin, Map.of("url", SERVER.url("cdn.test", html), "durationSec", 30)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("validation_failed"));
    }

    @Test
    void ssrfTargetsAreBlockedThroughTheApi() throws Exception {
        var admin = withRole("ADMIN");
        String redirect = "/r/" + UUID.randomUUID();
        SERVER.redirect(redirect, "http://169.254.169.254/latest/meta-data/");
        for (String url : List.of("http://10.0.0.1/a.png", "http://169.254.169.254/latest/meta-data/", "http://[::1]:" + SERVER.port() + "/a",
                SERVER.url("cdn.test", redirect))) {
            external(admin, Map.of("url", url)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("external_url_blocked"));
            assertEquals(0, countBySource(url), url);
        }
        external(admin, Map.of("url", "ftp://cdn.test/a.png")).andExpect(jsonPath("$.error.code").value("external_url_invalid"));
        external(admin, Map.of("url", "")).andExpect(status().isBadRequest());
    }
}
