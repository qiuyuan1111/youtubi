package com.bilimini;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.bilimini.entity.Video;
import com.bilimini.repository.VideoRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CommunityFeatureTests {
    private static final String AUTHORIZATION = "Authorization";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private VideoRepository videoRepository;

    @Test
    void danmakuWindowValidationAndModeration() throws Exception {
        String adminToken = login("admin", "admin123");
        String ownerToken = register(uniqueUsername());
        String otherToken = register(uniqueUsername());
        long videoId = publishVideo(ownerToken, adminToken);

        MvcResult created = mockMvc.perform(post("/api/videos/{id}/danmaku", videoId)
                        .header(AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("content", "第一条弹幕", "time", 3.5, "color", 0xFB7299))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.time").value(3.5))
                .andExpect(jsonPath("$.color").value("#FB7299"))
                .andReturn();
        long danmakuId = read(created).get("id").asLong();

        mockMvc.perform(get("/api/videos/{id}/danmaku", videoId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get("/api/videos/{id}/danmaku", videoId)
                        .param("start", "0").param("end", "10"))
                .andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get("/api/videos/{id}/danmaku", videoId)
                        .param("start", "10").param("end", "20"))
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(post("/api/videos/{id}/danmaku", videoId)
                        .header(AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("content", "负时间", "time", -1))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/videos/{id}/danmaku", videoId)
                        .header(AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("content", "非法颜色", "time", 1, "color", 0x123456))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(delete("/api/videos/{videoId}/danmaku/{id}", videoId, danmakuId)
                        .header(AUTHORIZATION, bearer(otherToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/videos/{videoId}/danmaku/{id}", videoId, danmakuId)
                        .header(AUTHORIZATION, bearer(ownerToken)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/videos/{id}/danmaku", videoId))
                .andExpect(jsonPath("$.length()").value(0));

        MvcResult moderated = mockMvc.perform(post("/api/videos/{id}/danmaku", videoId)
                        .header(AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("content", "待管理员处理", "time", 1.2))))
                .andExpect(status().isCreated())
                .andReturn();
        long moderatedId = read(moderated).get("id").asLong();

        mockMvc.perform(patch("/api/admin/danmaku/{id}/status", moderatedId)
                        .header(AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", 0))))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/videos/{id}/danmaku", videoId))
                .andExpect(jsonPath("$.length()").value(0));
        MvcResult adminList = mockMvc.perform(get("/api/admin/danmaku")
                        .header(AUTHORIZATION, bearer(adminToken))
                        .param("size", "50"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode moderatedEntry = null;
        for (JsonNode item : read(adminList).get("content")) {
            if (item.get("id").asLong() == moderatedId) {
                moderatedEntry = item;
            }
        }
        assertThat(moderatedEntry).isNotNull();
        assertThat(moderatedEntry.get("status").asInt()).isZero();
        assertThat(moderatedEntry.get("videoId").asLong()).isEqualTo(videoId);

        mockMvc.perform(patch("/api/admin/danmaku/{id}/status", moderatedId)
                        .header(AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", 1))))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/videos/{id}/danmaku", videoId))
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(post("/api/admin/videos/{id}/media/retry", videoId)
                        .header(AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("仅处理失败的视频可以重试"));

        Video video = videoRepository.findById(videoId).orElseThrow();
        video.setMediaStatus(3);
        video.setMediaError("模拟转码失败");
        videoRepository.save(video);
        // 测试环境媒体处理关闭（app.media.enabled=false），已失败的视频重试会命中开关校验
        mockMvc.perform(post("/api/admin/videos/{id}/media/retry", videoId)
                        .header(AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("媒体处理未启用"));
        mockMvc.perform(get("/api/admin/videos")
                        .header(AUTHORIZATION, bearer(adminToken))
                        .param("size", "30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].mediaStatus").exists());

        assertThat(auditActions(adminToken))
                .contains("DANMAKU_HIDE", "DANMAKU_RESTORE", "VIDEO_STATUS");
    }

    @Test
    void danmakuRateLimitRejectsSixthMessage() throws Exception {
        String adminToken = login("admin", "admin123");
        String ownerToken = register(uniqueUsername());
        String spammer = register(uniqueUsername());
        long videoId = publishVideo(ownerToken, adminToken);

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/videos/{id}/danmaku", videoId)
                            .header(AUTHORIZATION, bearer(spammer))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("content", "刷屏" + i, "time", 1 + i))))
                    .andExpect(status().isCreated());
        }
        mockMvc.perform(post("/api/videos/{id}/danmaku", videoId)
                        .header(AUTHORIZATION, bearer(spammer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("content", "第六条", "time", 8))))
                .andExpect(status().isTooManyRequests());
        mockMvc.perform(get("/api/videos/{id}/danmaku", videoId))
                .andExpect(jsonPath("$.length()").value(5));
    }

    @Test
    void taxonomyMaintenanceAndAuditTrail() throws Exception {
        String adminToken = login("admin", "admin123");
        String suffix = UUID.randomUUID().toString().substring(0, 6);

        MvcResult category = mockMvc.perform(post("/api/admin/categories")
                        .header(AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "测试分类" + suffix, "sortOrder", 5))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value(1))
                .andReturn();
        long categoryId = read(category).get("id").asLong();

        mockMvc.perform(post("/api/admin/categories")
                        .header(AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "测试分类" + suffix))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/admin/categories/{id}", categoryId)
                        .header(AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "测试分类" + suffix + "改", "status", 0, "sortOrder", 9))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(0))
                .andExpect(jsonPath("$.sortOrder").value(9));

        mockMvc.perform(put("/api/admin/categories/{id}", categoryId)
                        .header(AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "测试分类" + suffix + "改", "status", 3))))
                .andExpect(status().isBadRequest());

        MvcResult tag = mockMvc.perform(post("/api/admin/tags")
                        .header(AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "测试标签" + suffix))))
                .andExpect(status().isCreated())
                .andReturn();
        long tagId = read(tag).get("id").asLong();

        mockMvc.perform(put("/api/admin/tags/{id}", tagId)
                        .header(AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "测试标签" + suffix + "改", "status", 0))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(0));

        MvcResult categories = mockMvc.perform(get("/api/admin/categories")
                        .header(AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode categoryEntry = null;
        for (JsonNode item : read(categories)) {
            if (item.get("id").asLong() == categoryId) {
                categoryEntry = item;
            }
        }
        assertThat(categoryEntry).isNotNull();
        assertThat(categoryEntry.get("sortOrder").asInt()).isEqualTo(9);
        assertThat(categoryEntry.get("status").asInt()).isZero();

        assertThat(auditActions(adminToken))
                .contains("CATEGORY_CREATE", "CATEGORY_UPDATE", "TAG_CREATE", "TAG_UPDATE");
    }

    @Test
    void recommendationsReturnPublishedVideos() throws Exception {
        String adminToken = login("admin", "admin123");
        String ownerToken = register(uniqueUsername());
        String viewerToken = register(uniqueUsername());
        long categoryId = firstCategoryId();
        long videoId = uploadVideo(ownerToken, "推荐候选" + UUID.randomUUID().toString().substring(0, 6), categoryId);
        approveVideo(adminToken, videoId);

        mockMvc.perform(get("/api/recommendations").param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.content[0].reason").isNotEmpty())
                .andExpect(jsonPath("$.totalElements").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));

        MvcResult personalized = mockMvc.perform(get("/api/recommendations")
                        .header(AUTHORIZATION, bearer(viewerToken))
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode content = read(personalized).get("content");
        assertThat(content.size()).isGreaterThan(0);
        List<Long> ids = new ArrayList<>();
        content.forEach(item -> ids.add(item.get("id").asLong()));
        assertThat(ids).contains(videoId);
    }

    @Test
    void loginRateLimitLocksAfterFiveFailures() throws Exception {
        String username = uniqueUsername();
        register(username);

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("username", username, "password", "wrong-pass"))))
                    .andExpect(status().isBadRequest());
        }
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", "wrong-pass"))))
                .andExpect(status().isTooManyRequests());
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", "secret1"))))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void concurrentLikesKeepCounterConsistent() throws Exception {
        String adminToken = login("admin", "admin123");
        String ownerToken = register(uniqueUsername());
        long videoId = publishVideo(ownerToken, adminToken);

        int fans = 6;
        List<String> fanTokens = new ArrayList<>();
        for (int i = 0; i < fans; i++) {
            fanTokens.add(register(uniqueUsername()));
        }

        ExecutorService executor = Executors.newFixedThreadPool(fans);
        try {
            List<Callable<Integer>> tasks = new ArrayList<>();
            for (String token : fanTokens) {
                tasks.add(() -> mockMvc.perform(post("/api/videos/{id}/like", videoId)
                                .header(AUTHORIZATION, bearer(token)))
                        .andReturn().getResponse().getStatus());
            }
            List<Future<Integer>> results = executor.invokeAll(tasks);
            for (Future<Integer> result : results) {
                assertThat(result.get()).isEqualTo(200);
            }
        } finally {
            executor.shutdownNow();
        }

        mockMvc.perform(get("/api/videos/{id}", videoId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.likeCount").value(fans));
    }

    private long publishVideo(String ownerToken, String adminToken) throws Exception {
        long categoryId = firstCategoryId();
        long videoId = uploadVideo(ownerToken, "测试视频" + UUID.randomUUID().toString().substring(0, 8), categoryId);
        approveVideo(adminToken, videoId);
        return videoId;
    }

    private long uploadVideo(String token, String title, long categoryId) throws Exception {
        MockMultipartFile video = new MockMultipartFile(
                "video", "clip.mp4", "video/mp4", mp4Bytes());
        MvcResult result = mockMvc.perform(multipart("/api/videos")
                        .file(video)
                        .param("title", title)
                        .param("description", "测试简介")
                        .param("categoryId", String.valueOf(categoryId))
                        .header(AUTHORIZATION, bearer(token)))
                .andExpect(status().isCreated())
                .andReturn();
        return read(result).get("id").asLong();
    }

    private void approveVideo(String adminToken, long videoId) throws Exception {
        mockMvc.perform(patch("/api/admin/videos/{id}/status", videoId)
                        .header(AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", 1))))
                .andExpect(status().isNoContent());
    }

    private List<String> auditActions(String adminToken) throws Exception {
        List<String> actions = new ArrayList<>();
        int page = 0;
        while (page < 3) {
            MvcResult result = mockMvc.perform(get("/api/admin/audit-logs")
                            .header(AUTHORIZATION, bearer(adminToken))
                            .param("page", String.valueOf(page))
                            .param("size", "50"))
                    .andExpect(status().isOk())
                    .andReturn();
            JsonNode body = read(result);
            body.get("content").forEach(item -> actions.add(item.get("action").asText()));
            if (page + 1 >= body.get("totalPages").asInt()) {
                break;
            }
            page++;
        }
        return actions;
    }

    private long firstCategoryId() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/categories"))
                .andExpect(status().isOk())
                .andReturn();
        List<Map<String, Object>> categories = objectMapper.readValue(
                result.getResponse().getContentAsString(StandardCharsets.UTF_8), List.class);
        return ((Number) categories.get(0).get("id")).longValue();
    }

    private String register(String username) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", "secret1", "nickname", "用户" + username))))
                .andExpect(status().isCreated())
                .andReturn();
        return read(result).get("token").asText();
    }

    private String login(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return read(result).get("token").asText();
    }

    private JsonNode read(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private String uniqueUsername() {
        return "c" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }

    private byte[] mp4Bytes() {
        byte[] data = new byte[24];
        data[3] = 24;
        System.arraycopy("ftyp".getBytes(StandardCharsets.US_ASCII), 0, data, 4, 4);
        System.arraycopy("isom".getBytes(StandardCharsets.US_ASCII), 0, data, 8, 4);
        System.arraycopy("isom".getBytes(StandardCharsets.US_ASCII), 0, data, 16, 4);
        System.arraycopy("mp41".getBytes(StandardCharsets.US_ASCII), 0, data, 20, 4);
        return data;
    }
}
