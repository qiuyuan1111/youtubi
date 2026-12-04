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
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.commentCount").value(0));

        mockMvc.perform(get("/api/videos/{id}/comments", videoId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(delete("/api/videos/{id}", videoId).header(AUTHORIZATION, bearer(ownerToken)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/videos/{id}", videoId))
                .andExpect(status().isNotFound());
    }

    @Test
    void channelFollowNotificationTagAndReplyFlow() throws Exception {
        String adminToken = login("admin", "admin123");
        String authorToken = register(uniqueUsername());
        String fanToken = register(uniqueUsername());

        MvcResult me = mockMvc.perform(get("/api/users/me").header(AUTHORIZATION, bearer(authorToken)))
                .andExpect(status().isOk())
                .andReturn();
        long authorId = read(me).get("id").asLong();
        String authorNickname = read(me).get("nickname").asText();
        long categoryId = firstCategoryId();
        List<Map<String, Object>> tags = tags();
        long tag1 = tagId(tags, 0);
        long tag2 = tagId(tags, 1);
        long tag6 = tagId(tags, 5);
        String tag2Name = (String) tags.get(1).get("name");

        String title = "教程视频" + UUID.randomUUID().toString().substring(0, 8);
        MockMultipartFile video = new MockMultipartFile(
                "video", "clip.mp4", "video/mp4", mp4Bytes());
        MvcResult upload = mockMvc.perform(multipart("/api/videos")
                        .file(video)
                        .param("title", title)
                        .param("description", "一个教程视频")
                        .param("categoryId", String.valueOf(categoryId))
                        .param("tagIds", tag1 + "," + tag2)
                        .header(AUTHORIZATION, bearer(authorToken)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tags.length()").value(2))
                .andReturn();
        long videoId = read(upload).get("id").asLong();

        // 标签数量与有效性校验
        mockMvc.perform(put("/api/videos/{id}/tags", videoId)
                        .header(AUTHORIZATION, bearer(authorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("tagIds", List.of(tag1, tag2, tag1, tag1, tag1, tag1)))))
                .andExpect(status().isBadRequest());
        // 重复标签先去重再校验
        mockMvc.perform(put("/api/videos/{id}/tags", videoId)
                        .header(AUTHORIZATION, bearer(authorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("tagIds", List.of(tag1, tag2, tag1)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tags.length()").value(2));
        mockMvc.perform(put("/api/videos/{id}/tags", videoId)
                        .header(AUTHORIZATION, bearer(authorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("tagIds", List.of(tag1, tag2, tag6)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tags.length()").value(3));

        // 不能关注自己，公开主页可见性
        mockMvc.perform(post("/api/users/{id}/follow", authorId)
                        .header(AUTHORIZATION, bearer(authorToken)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/users/{id}", 99999999L))
                .andExpect(status().isNotFound());

        // 粉丝关注作者并收到关注关系单向生效
        mockMvc.perform(post("/api/users/{id}/follow", authorId)
                        .header(AUTHORIZATION, bearer(fanToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.following").value(true))
                .andExpect(jsonPath("$.followerCount").value(1));

        mockMvc.perform(get("/api/users/{id}", authorId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.followerCount").value(1))
                .andExpect(jsonPath("$.videoCount").value(0))
                .andExpect(jsonPath("$.self").value(false));

        // 关注者收到 FOLLOW 通知
        mockMvc.perform(get("/api/notifications").header(AUTHORIZATION, bearer(authorToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].type").value("FOLLOW"));

        // 管理员审核通过 → 作者收到 REVIEW 通知
        mockMvc.perform(patch("/api/admin/videos/{id}/status", videoId)
                        .header(AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", 1))))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/notifications").header(AUTHORIZATION, bearer(authorToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].type").value("REVIEW"));

        // 公开主页只展示已发布视频
        mockMvc.perform(get("/api/users/{id}/videos", authorId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
        mockMvc.perform(get("/api/users/{id}", authorId))
                .andExpect(jsonPath("$.videoCount").value(1));

        // 关注动态包含该视频
        mockMvc.perform(get("/api/feed/following").header(AUTHORIZATION, bearer(fanToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        // 标签与作者昵称均可搜索到公开视频
        mockMvc.perform(get("/api/videos").param("keyword", title))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
        mockMvc.perform(get("/api/videos").param("keyword", authorNickname))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
        mockMvc.perform(get("/api/videos").param("tagId", String.valueOf(tag6)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
        // 标签筛选与关键词组合时，关键词可命中视频的任意标签
        mockMvc.perform(get("/api/videos")
                        .param("tagId", String.valueOf(tag6))
                        .param("keyword", tag2Name))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        // 粉丝评论 → 作者收到 COMMENT 通知
        MvcResult comment = mockMvc.perform(post("/api/videos/{id}/comments", videoId)
                        .header(AUTHORIZATION, bearer(fanToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("content", "讲得真好"))))
                .andExpect(status().isCreated())
                .andReturn();
        long commentId = read(comment).get("id").asLong();

        mockMvc.perform(get("/api/notifications/unread-count").header(AUTHORIZATION, bearer(authorToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(3));

        // 作者回复 → 粉丝收到 REPLY 通知；粉丝回复作者时保留直接回复对象并挂到一级评论
        MvcResult reply = mockMvc.perform(post("/api/videos/{id}/comments", videoId)
                        .header(AUTHORIZATION, bearer(authorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("content", "谢谢支持", "parentId", commentId))))
                .andExpect(status().isCreated())
                .andReturn();
        long replyId = read(reply).get("id").asLong();

        MvcResult secondReply = mockMvc.perform(post("/api/videos/{id}/comments", videoId)
                        .header(AUTHORIZATION, bearer(fanToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("content", "再补充一句", "parentId", replyId))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.parentId").value(commentId))
                .andExpect(jsonPath("$.replyToUserId").value(authorId))
                .andExpect(jsonPath("$.replyToNickname").value(authorNickname))
                .andExpect(jsonPath("$.replyToCommentId").value(replyId))
                .andReturn();
        long secondReplyId = read(secondReply).get("id").asLong();

        mockMvc.perform(get("/api/notifications").header(AUTHORIZATION, bearer(fanToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].type").value("REPLY"));

        // 一级评论与回复列表
        mockMvc.perform(get("/api/videos/{id}/comments", videoId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].replyCount").value(2));
        mockMvc.perform(get("/api/videos/{id}/comments/{commentId}/replies", videoId, commentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        // 隐藏被回复的回复会沿回复链级联，恢复必须先恢复直接目标
        mockMvc.perform(patch("/api/admin/comments/{id}/status", replyId)
                        .header(AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", 0))))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/videos/{id}/comments/{commentId}/replies", videoId, commentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get("/api/videos/{id}/comments", videoId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].replyCount").value(0));
        mockMvc.perform(patch("/api/admin/comments/{id}/status", secondReplyId)
                        .header(AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", 1))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch("/api/admin/comments/{id}/status", replyId)
                        .header(AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", 1))))
                .andExpect(status().isNoContent());
        mockMvc.perform(patch("/api/admin/comments/{id}/status", secondReplyId)
                        .header(AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", 1))))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/videos/{id}/comments/{commentId}/replies", videoId, commentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
        mockMvc.perform(get("/api/videos/{id}/comments", videoId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].replyCount").value(2));

        // 已读操作
        MvcResult notifications = mockMvc.perform(get("/api/notifications")
                        .header(AUTHORIZATION, bearer(fanToken)))
                .andExpect(status().isOk())
                .andReturn();
        long notificationId = read(notifications).get("content").get(0).get("id").asLong();
        mockMvc.perform(patch("/api/notifications/{id}/read", notificationId)
                        .header(AUTHORIZATION, bearer(fanToken)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/notifications/unread-count").header(AUTHORIZATION, bearer(fanToken)))
                .andExpect(jsonPath("$.count").value(0));
        mockMvc.perform(patch("/api/notifications/read-all")
                        .header(AUTHORIZATION, bearer(fanToken)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/notifications/unread-count").header(AUTHORIZATION, bearer(fanToken)))
                .andExpect(jsonPath("$.count").value(0));
        mockMvc.perform(patch("/api/notifications/read-all")
                        .header(AUTHORIZATION, bearer(authorToken)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/notifications/unread-count").header(AUTHORIZATION, bearer(authorToken)))
                .andExpect(jsonPath("$.count").value(0));

        // 取消关注后动态清空
        mockMvc.perform(post("/api/users/{id}/follow", authorId)
                        .header(AUTHORIZATION, bearer(fanToken)))
                .andExpect(jsonPath("$.following").value(false))
                .andExpect(jsonPath("$.followerCount").value(0));
        mockMvc.perform(get("/api/feed/following").header(AUTHORIZATION, bearer(fanToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        // 视频基本信息和标签一次保存；普通作者修改已发布标签后重新进入审核
        mockMvc.perform(put("/api/videos/{id}", videoId)
                        .header(AUTHORIZATION, bearer(authorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "title", title,
                                "description", "一个教程视频",
                                "categoryId", categoryId,
                                "tagIds", List.of(tag1)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(0))
                .andExpect(jsonPath("$.tags.length()").value(1));
        mockMvc.perform(get("/api/videos").param("tagId", String.valueOf(tag1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(patch("/api/admin/videos/{id}/status", videoId)
                        .header(AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", 1))))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/videos").param("tagId", String.valueOf(tag1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    private long currentUserId(String token) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/users/me").header(AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andReturn();
        return read(result).get("id").asLong();
    }

    private List<Map<String, Object>> tags() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/tags"))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readValue(
                result.getResponse().getContentAsString(StandardCharsets.UTF_8), List.class);
    }

    private long tagId(List<Map<String, Object>> tags, int index) {
        return ((Number) tags.get(index).get("id")).longValue();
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
