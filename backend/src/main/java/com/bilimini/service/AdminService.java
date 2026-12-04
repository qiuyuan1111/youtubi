package com.bilimini.service;

import com.bilimini.config.NotFoundException;
import com.bilimini.dto.PageResponse;
import com.bilimini.entity.User;
import com.bilimini.entity.Video;
import com.bilimini.entity.VideoComment;
import com.bilimini.repository.UserRepository;
import com.bilimini.repository.VideoCommentRepository;
import com.bilimini.repository.VideoRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class AdminService {
    private final UserRepository userRepository;
    private final VideoRepository videoRepository;
    private final VideoCommentRepository commentRepository;
    private final NotificationService notificationService;
    private final VideoService videoService;
    private final AuditService auditService;

    public AdminService(
            UserRepository userRepository,
            VideoRepository videoRepository,
            VideoCommentRepository commentRepository,
            NotificationService notificationService,
            VideoService videoService,
            AuditService auditService) {
        this.userRepository = userRepository;
        this.videoRepository = videoRepository;
        this.commentRepository = commentRepository;
        this.notificationService = notificationService;
        this.videoService = videoService;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> dashboard() {
        long totalVideos = videoRepository.count();
        long publishedVideos = videoRepository.countByStatus(1);
        long pendingVideos = videoRepository.countByStatus(0);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalUsers", userRepository.count());
        result.put("activeUsers", userRepository.countByStatus(1));
        result.put("totalVideos", totalVideos);
        result.put("publishedVideos", publishedVideos);
        result.put("pendingVideos", pendingVideos);
        result.put("hiddenVideos", totalVideos - publishedVideos - pendingVideos);
        result.put("totalComments", commentRepository.count());
        result.put("visibleComments", commentRepository.countByStatus(1));
        return result;
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> users(int page, int size) {
        return PageResponse.of(userRepository.findAll(pageRequest(page, size)).map(this::userView));
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> videos(int page, int size) {
        return PageResponse.of(videoRepository.findAll(pageRequest(page, size)).map(this::videoView));
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> comments(int page, int size) {
        return PageResponse.of(commentRepository.findAll(pageRequest(page, size)).map(this::commentView));
    }

    @Transactional
    public void changeUserStatus(Long id, int status, User administrator) {
        if (status != 0 && status != 1) {
            throw new IllegalArgumentException("用户状态只能是0或1");
        }
        if (administrator.getId().equals(id) && status == 0) {
            throw new IllegalArgumentException("不能禁用当前管理员账号");
        }
        User user = userRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("用户不存在"));
        int previous = user.getStatus();
        user.setStatus(status);
        userRepository.save(user);
        if (previous != status) {
            auditService.record(administrator, status == 0 ? "USER_DISABLE" : "USER_ENABLE",
                    "USER", id, user.getNickname());
        }
    }

    @Transactional
    public void changeVideoStatus(Long id, int status, User administrator) {
        if (status < 0 || status > 2) {
            throw new IllegalArgumentException("视频状态只能是0、1或2");
        }
        Video video = videoRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("视频不存在"));
        int previous = video.getStatus();
        video.setStatus(status);
        videoRepository.save(video);
        if (previous != status) {
            auditService.record(administrator, "VIDEO_STATUS", "VIDEO", id,
                    "状态 " + previous + " -> " + status + "，" + video.getTitle());
        }
        if (previous != status && (previous == 1 || status == 1)) {
            videoService.refreshTagUsage(video);
        }
        if (previous != status && (status == 1 || status == 2)) {
            try {
                String content = status == 1
                        ? "你的视频《" + video.getTitle() + "》已通过审核"
                        : "你的视频《" + video.getTitle() + "》已被管理员下架";
                notificationService.create(video.getUser().getId(), administrator.getId(),
                        "REVIEW", "VIDEO", id, content);
            } catch (RuntimeException ignored) {
                // 通知创建失败不影响审核操作
            }
        }
    }

    @Transactional
    public void changeCommentStatus(Long id, int status, User administrator) {
        if (status != 0 && status != 1) {
            throw new IllegalArgumentException("评论状态只能是0或1");
        }
        VideoComment comment = commentRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("评论不存在"));
        if (comment.getStatus() == status) {
            return;
        }
        Video video = videoRepository.findByIdForUpdate(comment.getVideo().getId())
                .orElseThrow(() -> new NotFoundException("视频不存在"));
        if (status == 1) {
            VideoComment parent = comment.getParent();
            if (parent != null && parent.getStatus() != 1) {
                throw new IllegalArgumentException("父评论已隐藏，请先恢复父评论");
            }
            VideoComment replyTo = comment.getReplyToComment();
            if (replyTo != null && replyTo.getStatus() != 1) {
                throw new IllegalArgumentException("被回复的评论已隐藏，请先恢复它");
            }
            comment.setStatus(1);
            video.setCommentCount(video.getCommentCount() + 1);
            commentRepository.save(comment);
            videoRepository.save(video);
            auditService.record(administrator, "COMMENT_RESTORE", "COMMENT", id,
                    comment.getContent().substring(0, Math.min(100, comment.getContent().length())));
            return;
        }

        List<VideoComment> all = commentRepository.findByVideoId(video.getId());
        Set<Long> removedIds = new HashSet<>();
        removedIds.add(comment.getId());
        boolean changed = true;
        while (changed) {
            changed = false;
            for (VideoComment item : all) {
                boolean followsHiddenParent = item.getParent() != null
                        && removedIds.contains(item.getParent().getId());
                boolean repliesToHiddenComment = item.getReplyToComment() != null
                        && removedIds.contains(item.getReplyToComment().getId());
                if ((followsHiddenParent || repliesToHiddenComment) && removedIds.add(item.getId())) {
                    changed = true;
                }
            }
        }
        List<VideoComment> toHide = new ArrayList<>();
        for (VideoComment item : all) {
            if (removedIds.contains(item.getId()) && item.getStatus() == 1) {
                item.setStatus(0);
                toHide.add(item);
            }
        }
        if (!toHide.isEmpty()) {
            commentRepository.saveAll(toHide);
            video.setCommentCount(Math.max(0, video.getCommentCount() - toHide.size()));
            videoRepository.save(video);
            auditService.record(administrator, "COMMENT_HIDE", "COMMENT", id,
                    "级联隐藏 " + toHide.size() + " 条评论");
        }
    }

    private PageRequest pageRequest(int page, int size) {
        return PageRequest.of(Math.max(0, page), Math.min(Math.max(size, 1), 30),
                Sort.by(Sort.Direction.DESC, "createTime"));
    }

    private Map<String, Object> userView(User user) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", user.getId());
        result.put("username", user.getUsername());
        result.put("nickname", user.getNickname());
        result.put("role", user.getRole());
        result.put("status", user.getStatus());
        result.put("createTime", user.getCreateTime());
        return result;
    }

    private Map<String, Object> videoView(Video video) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", video.getId());
        result.put("title", video.getTitle());
        result.put("authorId", video.getUser().getId());
        result.put("authorName", video.getUser().getNickname());
        result.put("categoryName", video.getCategory().getName());
        result.put("status", video.getStatus());
        result.put("viewCount", video.getViewCount());
        result.put("commentCount", video.getCommentCount());
        result.put("mediaStatus", video.getMediaStatus());
        result.put("mediaError", video.getMediaError());
        result.put("createTime", video.getCreateTime());
        return result;
    }

    private Map<String, Object> commentView(VideoComment comment) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", comment.getId());
        result.put("content", comment.getContent());
        result.put("userId", comment.getUser().getId());
        result.put("nickname", comment.getUser().getNickname());
        result.put("videoId", comment.getVideo().getId());
        result.put("videoTitle", comment.getVideo().getTitle());
        result.put("status", comment.getStatus());
        result.put("createTime", comment.getCreateTime());
        return result;
    }
}
