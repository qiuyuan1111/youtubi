package com.bilimini;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.util.List;
import java.util.Map;
import java.util.UUID;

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
class ApiFlowTests {
    private static final String AUTHORIZATION = "Authorization";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void registerLoginAndUpdateProfile() throws Exception {
        String username = uniqueUsername();
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", "secret1", "nickname", "测试用户"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").isNotEmpty());

        String token = login(username, "secret1");
        mockMvc.perform(get("/api/users/me").header(AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(username));

        mockMvc.perform(put("/api/users/me")
                        .header(AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("nickname", "新昵称", "introduction", "个人简介"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("新昵称"))
                .andExpect(jsonPath("$.introduction").value("个人简介"));

        MockMultipartFile avatar = new MockMultipartFile(
                "avatar", "avatar.jpg", "image/jpeg", jpegBytes());
        mockMvc.perform(multipart("/api/users/me/avatar")
                        .file(avatar)
                        .header(AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatar").isNotEmpty());

        mockMvc.perform(put("/api/users/me/password")
                        .header(AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("oldPassword", "secret1", "newPassword", "secret2"))))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/users/me").header(AUTHORIZATION, bearer(token)))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", "secret1"))))
                .andExpect(status().isBadRequest());
        login(username, "secret2");
    }

    @Test
    void uploadReviewInteractEditAndDeleteVideo() throws Exception {
        String adminToken = login("admin", "admin123");
        String owner = uniqueUsername();
        String ownerToken = register(owner);
        String otherToken = register(uniqueUsername());

        long categoryId = firstCategoryId();
        String title = "测试视频" + UUID.randomUUID().toString().substring(0, 8);

        MockMultipartFile video = new MockMultipartFile(
                "video", "clip.mp4", "video/mp4", mp4Bytes());
        MockMultipartFile cover = new MockMultipartFile(
                "cover", "cover.jpg", "image/jpeg", jpegBytes());

        MvcResult upload = mockMvc.perform(multipart("/api/videos")
                        .file(video)
                        .file(cover)
                        .param("title", title)
                        .param("description", "测试简介")
                        .param("categoryId", String.valueOf(categoryId))
                        .header(AUTHORIZATION, bearer(ownerToken)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value(0))
                .andReturn();
        long videoId = read(upload).get("id").asLong();

        mockMvc.perform(get("/api/videos").param("keyword", title))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(get("/api/videos/{id}", videoId))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/videos/{id}/comments", videoId))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/videos/{id}/comments", videoId)
                        .header(AUTHORIZATION, bearer(otherToken)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/videos/{id}/comments", videoId)
                        .header(AUTHORIZATION, bearer(ownerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get("/api/videos/{id}", videoId).header(AUTHORIZATION, bearer(ownerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(0));

        mockMvc.perform(put("/api/videos/{id}", videoId)
                        .header(AUTHORIZATION, bearer(otherToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("title", "篡改标题", "description", "", "categoryId", categoryId))))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/admin/videos/{id}/status", videoId)
                        .header(AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", 1))))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/videos").param("keyword", title))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].authorName").isNotEmpty());

        mockMvc.perform(get("/api/videos/{id}", videoId).header(AUTHORIZATION, bearer(ownerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(1))
                .andExpect(jsonPath("$.viewCount").value(1));

        mockMvc.perform(post("/api/videos/{id}/like", videoId).header(AUTHORIZATION, bearer(ownerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.liked").value(true))
                .andExpect(jsonPath("$.likeCount").value(1));

        mockMvc.perform(post("/api/videos/{id}/favorite", videoId).header(AUTHORIZATION, bearer(ownerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.favorited").value(true));

        MvcResult comment = mockMvc.perform(post("/api/videos/{id}/comments", videoId)
                        .header(AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("content", "第一条评论"))))
                .andExpect(status().isCreated())
                .andReturn();
        long commentId = read(comment).get("id").asLong();

        mockMvc.perform(get("/api/videos/{id}/comments", videoId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(put("/api/videos/{id}", videoId)
                        .header(AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("title", title + "改", "description", "新简介", "categoryId", categoryId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value(title + "改"))
                .andExpect(jsonPath("$.status").value(0));

        mockMvc.perform(get("/api/videos").param("keyword", title + "改"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(patch("/api/admin/videos/{id}/status", videoId)
                        .header(AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", 1))))
                .andExpect(status().isNoContent());

        mockMvc.perform(delete("/api/videos/{id}/comments/{commentId}", videoId, commentId)
                        .header(AUTHORIZATION, bearer(ownerToken)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/videos/{id}/comments", videoId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(delete("/api/videos/{id}", videoId).header(AUTHORIZATION, bearer(ownerToken)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/videos/{id}", videoId))
                .andExpect(status().isNotFound());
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

    private long firstCategoryId() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/categories"))
                .andExpect(status().isOk())
                .andReturn();
        List<Map<String, Object>> categories = objectMapper.readValue(
                result.getResponse().getContentAsString(), List.class);
        return ((Number) categories.get(0).get("id")).longValue();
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
        return "u" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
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

    private byte[] jpegBytes() {
        return new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00};
    }
}
