package com.bilimini.service;

import com.bilimini.config.ForbiddenException;
import com.bilimini.config.NotFoundException;
import com.bilimini.dto.PageResponse;
import com.bilimini.dto.UpdateVideoRequest;
import com.bilimini.entity.User;
import com.bilimini.entity.Video;
import com.bilimini.entity.VideoCategory;
import com.bilimini.entity.VideoFavorite;
import com.bilimini.entity.WatchHistory;
import com.bilimini.repository.VideoCategoryRepository;
import com.bilimini.repository.VideoCommentRepository;
import com.bilimini.repository.VideoFavoriteRepository;
import com.bilimini.repository.VideoLikeRepository;
import com.bilimini.repository.VideoRepository;
import com.bilimini.repository.WatchHistoryRepository;
import com.bilimini.util.VideoDurationReader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

@Service
public class VideoService {
    private static final Logger log = LoggerFactory.getLogger(VideoService.class);

    private final VideoRepository videoRepository;
    private final VideoCategoryRepository categoryRepository;
    private final VideoFavoriteRepository favoriteRepository;
    private final VideoLikeRepository likeRepository;
    private final VideoCommentRepository commentRepository;
    private final WatchHistoryRepository historyRepository;
    private final StorageService storageService;
    private final HistoryWriter historyWriter;

    public VideoService(
            VideoRepository videoRepository,
            VideoCategoryRepository categoryRepository,
            VideoFavoriteRepository favoriteRepository,
            VideoLikeRepository likeRepository,
            VideoCommentRepository commentRepository,
            WatchHistoryRepository historyRepository,
            StorageService storageService,
            HistoryWriter historyWriter) {
        this.videoRepository = videoRepository;
        this.categoryRepository = categoryRepository;
        this.favoriteRepository = favoriteRepository;
        this.likeRepository = likeRepository;
        this.commentRepository = commentRepository;
        this.historyRepository = historyRepository;
        this.storageService = storageService;
        this.historyWriter = historyWriter;
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> list(String keyword, Long categoryId, String sort, int page, int size) {
        PageRequest pageable = pageRequest(page, size, sortOf(sort));
        boolean hasKeyword = keyword != null && !keyword.isBlank();
        boolean hasCategory = categoryId != null;
        Page<Video> result;
        if (hasKeyword && hasCategory) {
            result = videoRepository.findByStatusAndCategoryIdAndTitleContainingIgnoreCase(
                    1, categoryId, keyword.trim(), pageable);
        } else if (hasKeyword) {
            result = videoRepository.findByStatusAndTitleContainingIgnoreCase(1, keyword.trim(), pageable);
        } else if (hasCategory) {
            result = videoRepository.findByStatusAndCategoryId(1, categoryId, pageable);
        } else {
            result = videoRepository.findByStatus(1, pageable);
        }
        return PageResponse.of(result.map(this::summaryView));
    }

    @Transactional
    public Map<String, Object> detail(Long id, Optional<User> viewer) {
        Video video = videoRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("视频不存在"));
        boolean owner = viewer.map(user -> user.getId().equals(video.getUser().getId())).orElse(false);
        boolean admin = viewer.map(user -> "ADMIN".equals(user.getRole())).orElse(false);
        if (video.getStatus() != 1 && !owner && !admin) {
            throw new NotFoundException("视频不存在");
        }

        long viewCount = video.getViewCount() == null ? 0 : video.getViewCount();
        if (video.getStatus() == 1) {
            videoRepository.incrementViewCount(id);
            Long current = videoRepository.findViewCountById(id);
            viewCount = current == null ? viewCount + 1 : current;
        }

        WatchHistory history = null;
        if (viewer.isPresent()) {
            Long viewerId = viewer.get().getId();
            history = historyRepository.findByUserIdAndVideoId(viewerId, id).orElse(null);
            if (history == null) {
                try {
                    historyWriter.createIfAbsent(viewerId, id);
                } catch (DataIntegrityViolationException ignored) {
                    // 并发首次访问时唯一键冲突，历史已由另一请求写入
                }
                history = historyRepository.findByUserIdAndVideoId(viewerId, id).orElse(null);
            }
        }

        Map<String, Object> result = fullView(video);
        result.put("viewCount", viewCount);
        if (history != null) {
            result.put("progress", history.getProgress());
        }
        result.put("liked", viewer.flatMap(user -> likeRepository.findByUserIdAndVideoId(user.getId(), id)).isPresent());
        result.put("favorited", viewer.flatMap(user -> favoriteRepository.findByUserIdAndVideoId(user.getId(), id)).isPresent());
        return result;
    }

    @Transactional
    public Map<String, Object> upload(
            User user,
            String title,
            String description,
            Long categoryId,
            MultipartFile videoFile,
            MultipartFile coverFile) {
        validateTitle(title);
        validateDescription(description);
        VideoCategory category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new IllegalArgumentException("视频分类不存在"));

        String videoUrl = null;
        String coverUrl = null;
        try {
            videoUrl = storageService.storeVideo(videoFile);
            if (coverFile != null && !coverFile.isEmpty()) {
                coverUrl = storageService.storeCover(coverFile);
            }

            Video video = new Video();
            video.setUser(user);
            video.setCategory(category);
            video.setTitle(title.trim());
            video.setDescription(description == null ? "" : description.trim());
            video.setVideoUrl(videoUrl);
            video.setCoverUrl(coverUrl);
            video.setDuration(VideoDurationReader.readSeconds(
                    storageService.resolve(videoUrl), extensionOf(videoFile.getOriginalFilename())));
            video.setStatus(0);
            Video saved = videoRepository.saveAndFlush(video);
            log.info("用户 {} 上传视频 {}（待审核）", user.getId(), saved.getId());
            return fullView(saved);
        } catch (RuntimeException exception) {
            storageService.deleteByUrl(videoUrl);
            storageService.deleteByUrl(coverUrl);
            throw exception;
        }
    }

    @Transactional
    public Map<String, Object> update(Long id, User user, UpdateVideoRequest request) {
        Video video = videoRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("视频不存在"));
        if (!isOwnerOrAdmin(video, user)) {
            throw new ForbiddenException("无权修改该视频");
        }
        validateTitle(request.title());
        VideoCategory category = categoryRepository.findById(request.categoryId())
                .orElseThrow(() -> new IllegalArgumentException("视频分类不存在"));

        String newTitle = request.title().trim();
        String newDescription = request.description() == null ? "" : request.description().trim();
        boolean changed = !newTitle.equals(video.getTitle())
                || !Objects.equals(video.getDescription(), newDescription)
                || !category.getId().equals(video.getCategory().getId());

        video.setTitle(newTitle);
        video.setDescription(newDescription);
        video.setCategory(category);
        if (changed && !"ADMIN".equals(user.getRole()) && video.getStatus() == 1) {
            video.setStatus(0);
            log.info("用户 {} 修改视频 {} 的内容，已重新进入审核", user.getId(), id);
        }
        videoRepository.save(video);
        log.info("用户 {} 修改视频 {}", user.getId(), id);
        return fullView(video);
    }

    @Transactional
    public void delete(Long id, User user) {
        Video video = videoRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("视频不存在"));
        if (!isOwnerOrAdmin(video, user)) {
            throw new ForbiddenException("无权删除该视频");
        }

        commentRepository.detachReplies(id);
        commentRepository.deleteByVideoId(id);
        likeRepository.deleteByVideoId(id);
        favoriteRepository.deleteByVideoId(id);
        historyRepository.deleteByVideoId(id);

        String videoUrl = video.getVideoUrl();
        String coverUrl = video.getCoverUrl();
        videoRepository.delete(video);
        videoRepository.flush();
        storageService.deleteByUrl(videoUrl);
        storageService.deleteByUrl(coverUrl);
        log.info("用户 {} 删除视频 {}", user.getId(), id);
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> mine(User user, int page, int size) {
        Page<Video> result = videoRepository.findByUserId(
                user.getId(), pageRequest(page, size, Sort.by(Sort.Direction.DESC, "createTime")));
        return PageResponse.of(result.map(this::summaryView));
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> favorites(User user, int page, int size) {
        Page<VideoFavorite> result = favoriteRepository.findPublishedByUserId(
                user.getId(), pageRequest(page, size, Sort.by(Sort.Direction.DESC, "createTime")));
        return PageResponse.of(result.map(favorite -> summaryView(favorite.getVideo())));
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> history(User user, int page, int size) {
        Page<WatchHistory> result = historyRepository.findPublishedByUserId(
                user.getId(), pageRequest(page, size, Sort.by(Sort.Direction.DESC, "watchTime")));
        return PageResponse.of(result.map(item -> {
            Map<String, Object> value = summaryView(item.getVideo());
            value.put("progress", item.getProgress());
            value.put("watchTime", item.getWatchTime());
            return value;
        }));
    }

    @Transactional
    public void updateProgress(User user, Long videoId, int progress) {
        Video video = videoRepository.findById(videoId)
                .orElseThrow(() -> new NotFoundException("视频不存在"));
        if (video.getStatus() != 1) {
            throw new IllegalArgumentException("视频暂不可播放");
        }
        try {
            historyWriter.createIfAbsent(user.getId(), videoId);
        } catch (DataIntegrityViolationException ignored) {
            // 并发首次访问时唯一键冲突，记录已存在
        }
        historyRepository.findByUserIdAndVideoId(user.getId(), videoId).ifPresent(history -> {
            history.setProgress(Math.max(0, progress));
            historyRepository.save(history);
        });
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> categories() {
        return categoryRepository.findAllByStatusOrderBySortOrderAsc(1).stream()
                .map(category -> Map.<String, Object>of("id", category.getId(), "name", category.getName()))
                .toList();
    }

    private boolean isOwnerOrAdmin(Video video, User user) {
        return video.getUser().getId().equals(user.getId()) || "ADMIN".equals(user.getRole());
    }

    private void validateTitle(String title) {
        if (title == null || title.isBlank() || title.trim().length() > 100) {
            throw new IllegalArgumentException("视频标题长度应为1至100个字符");
        }
    }

    private void validateDescription(String description) {
        if (description != null && description.trim().length() > 2000) {
            throw new IllegalArgumentException("视频简介不能超过2000个字符");
        }
    }

    private PageRequest pageRequest(int page, int size, Sort sort) {
        return PageRequest.of(Math.max(0, page), Math.min(Math.max(size, 1), 30), sort);
    }

    private Sort sortOf(String sort) {
        if ("views".equalsIgnoreCase(sort)) {
            return Sort.by(Sort.Order.desc("viewCount"), Sort.Order.desc("createTime"));
        }
        return Sort.by(Sort.Order.desc("createTime"));
    }

    private String extensionOf(String filename) {
        int index = filename == null ? -1 : filename.lastIndexOf('.');
        return index < 0 ? "" : filename.substring(index + 1).toLowerCase(Locale.ROOT);
    }

    private Map<String, Object> summaryView(Video video) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", video.getId());
        result.put("title", video.getTitle());
        result.put("coverUrl", video.getCoverUrl());
        result.put("authorId", video.getUser().getId());
        result.put("authorName", video.getUser().getNickname());
        result.put("authorAvatar", video.getUser().getAvatar());
        result.put("categoryId", video.getCategory().getId());
        result.put("categoryName", video.getCategory().getName());
        result.put("viewCount", video.getViewCount());
        result.put("likeCount", video.getLikeCount());
        result.put("favoriteCount", video.getFavoriteCount());
        result.put("commentCount", video.getCommentCount());
        result.put("duration", video.getDuration());
        result.put("status", video.getStatus());
        result.put("createTime", video.getCreateTime());
        return result;
    }

    private Map<String, Object> fullView(Video video) {
        Map<String, Object> result = summaryView(video);
        result.put("description", video.getDescription());
        result.put("videoUrl", video.getVideoUrl());
        result.put("duration", video.getDuration());
        return result;
    }
}
