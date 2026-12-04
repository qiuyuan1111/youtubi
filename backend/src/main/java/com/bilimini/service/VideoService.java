package com.bilimini.service;

import com.bilimini.config.ForbiddenException;
import com.bilimini.config.NotFoundException;
import com.bilimini.dto.PageResponse;
import com.bilimini.dto.UpdateVideoRequest;
import com.bilimini.entity.User;
import com.bilimini.entity.Video;
import com.bilimini.entity.VideoCategory;
import com.bilimini.entity.VideoFavorite;
import com.bilimini.entity.VideoTag;
import com.bilimini.entity.WatchHistory;
import com.bilimini.repository.VideoCategoryRepository;
import com.bilimini.repository.VideoCommentRepository;
import com.bilimini.repository.VideoFavoriteRepository;
import com.bilimini.repository.VideoLikeRepository;
import com.bilimini.repository.VideoRepository;
import com.bilimini.repository.VideoTagRepository;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

@Service
public class VideoService {
    private static final Logger log = LoggerFactory.getLogger(VideoService.class);
    private static final int MAX_TAGS = 5;

    private final VideoRepository videoRepository;
    private final VideoCategoryRepository categoryRepository;
    private final VideoFavoriteRepository favoriteRepository;
    private final VideoLikeRepository likeRepository;
    private final VideoCommentRepository commentRepository;
    private final WatchHistoryRepository historyRepository;
    private final VideoTagRepository tagRepository;
    private final StorageService storageService;
    private final HistoryWriter historyWriter;

    public VideoService(
            VideoRepository videoRepository,
            VideoCategoryRepository categoryRepository,
            VideoFavoriteRepository favoriteRepository,
            VideoLikeRepository likeRepository,
            VideoCommentRepository commentRepository,
            WatchHistoryRepository historyRepository,
            VideoTagRepository tagRepository,
            StorageService storageService,
            HistoryWriter historyWriter) {
        this.videoRepository = videoRepository;
        this.categoryRepository = categoryRepository;
        this.favoriteRepository = favoriteRepository;
        this.likeRepository = likeRepository;
        this.commentRepository = commentRepository;
        this.historyRepository = historyRepository;
        this.tagRepository = tagRepository;
        this.storageService = storageService;
        this.historyWriter = historyWriter;
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> list(
            String keyword, Long categoryId, Long tagId, String sort, int page, int size) {
        PageRequest pageable = pageRequest(page, size, sortOf(sort));
        boolean hasKeyword = keyword != null && !keyword.isBlank();
        if (tagId != null) {
            requireActiveTag(tagId);
        }
        Page<Video> result;
        if (hasKeyword) {
            String pattern = "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
            result = videoRepository.search(categoryId, tagId, pattern, pageable);
        } else if (tagId != null) {
            result = videoRepository.findDistinctByStatusAndTagsId(1, tagId, pageable);
        } else if (categoryId != null) {
            result = videoRepository.findByStatusAndCategoryId(1, categoryId, pageable);
        } else {
            result = videoRepository.findByStatus(1, pageable);
        }
        return PageResponse.of(result.map(this::videoSummary));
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
            String tagIds,
            MultipartFile videoFile,
            MultipartFile coverFile) {
        validateTitle(title);
        validateDescription(description);
        VideoCategory category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new IllegalArgumentException("视频分类不存在"));
        Set<VideoTag> tags = resolveTags(parseTagIds(tagIds));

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
            video.setTags(tags);
            Video saved = videoRepository.saveAndFlush(video);
            tags.forEach(tag -> refreshUseCount(tag.getId()));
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
        Set<Long> previousAllTagIds = ids(video.getTags());
        // 已禁用的标签不会展示，也不参与“是否修改”判断，避免误触发重审并丢失旧关联
        Set<Long> previousTagIds = activeTagIds(video.getTags());
        Set<VideoTag> newTags = request.tagIds() == null ? null : resolveTags(request.tagIds());
        Set<Long> newTagIds = newTags == null ? previousTagIds : ids(newTags);
        boolean tagsChanged = !previousTagIds.equals(newTagIds);
        boolean changed = !newTitle.equals(video.getTitle())
                || !Objects.equals(video.getDescription(), newDescription)
                || !category.getId().equals(video.getCategory().getId())
                || tagsChanged;

        video.setTitle(newTitle);
        video.setDescription(newDescription);
        video.setCategory(category);
        if (newTags != null && tagsChanged) {
            video.setTags(newTags);
        }
        boolean reviewReset = false;
        if (changed && !"ADMIN".equals(user.getRole()) && video.getStatus() == 1) {
            video.setStatus(0);
            reviewReset = true;
            log.info("用户 {} 修改视频 {} 的内容，已重新进入审核", user.getId(), id);
        }
        videoRepository.save(video);
        if (tagsChanged || reviewReset) {
            Set<Long> refreshIds = new java.util.HashSet<>(previousAllTagIds);
            refreshIds.addAll(newTagIds);
            refreshIds.forEach(this::refreshUseCount);
        }
        log.info("用户 {} 修改视频 {}", user.getId(), id);
        return fullView(video);
    }

    @Transactional
    public Map<String, Object> updateTags(Long id, User user, List<Long> tagIds) {
        Video video = videoRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("视频不存在"));
        if (!isOwnerOrAdmin(video, user)) {
            throw new ForbiddenException("无权修改该视频标签");
        }
        Set<Long> previousAllIds = ids(video.getTags());
        Set<Long> previousIds = activeTagIds(video.getTags());
        Set<VideoTag> tags = resolveTags(tagIds);
        Set<Long> nextIds = ids(tags);
        boolean changed = !previousIds.equals(nextIds);
        if (changed) {
            video.setTags(tags);
            if (!"ADMIN".equals(user.getRole()) && video.getStatus() == 1) {
                video.setStatus(0);
                log.info("用户 {} 修改视频 {} 的标签，已重新进入审核", user.getId(), id);
            }
            videoRepository.save(video);
            Set<Long> refreshIds = new java.util.HashSet<>(previousAllIds);
            refreshIds.addAll(nextIds);
            refreshIds.forEach(this::refreshUseCount);
        }
        return fullView(video);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> tags() {
        return tagRepository.findAllByStatusOrderByIdAsc(1).stream()
                .map(tag -> Map.<String, Object>of("id", tag.getId(), "name", tag.getName()))
                .toList();
    }

    @Transactional
    public void delete(Long id, User user) {
        Video video = videoRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("视频不存在"));
        if (!isOwnerOrAdmin(video, user)) {
            throw new ForbiddenException("无权删除该视频");
        }

        Set<Long> tagIds = new java.util.HashSet<>();
        video.getTags().forEach(tag -> tagIds.add(tag.getId()));

        commentRepository.detachReplyTargets(id);
        commentRepository.detachReplies(id);
        commentRepository.deleteByVideoId(id);
        likeRepository.deleteByVideoId(id);
        favoriteRepository.deleteByVideoId(id);
        historyRepository.deleteByVideoId(id);

        String videoUrl = video.getVideoUrl();
        String coverUrl = video.getCoverUrl();
        videoRepository.delete(video);
        videoRepository.flush();
        tagIds.forEach(this::refreshUseCount);
        storageService.deleteByUrl(videoUrl);
        storageService.deleteByUrl(coverUrl);
        log.info("用户 {} 删除视频 {}", user.getId(), id);
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> mine(User user, int page, int size) {
        Page<Video> result = videoRepository.findByUserId(
                user.getId(), pageRequest(page, size, Sort.by(Sort.Direction.DESC, "createTime")));
        return PageResponse.of(result.map(this::videoSummary));
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> favorites(User user, int page, int size) {
        Page<VideoFavorite> result = favoriteRepository.findPublishedByUserId(
                user.getId(), pageRequest(page, size, Sort.by(Sort.Direction.DESC, "createTime")));
        return PageResponse.of(result.map(favorite -> videoSummary(favorite.getVideo())));
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> history(User user, int page, int size) {
        Page<WatchHistory> result = historyRepository.findPublishedByUserId(
                user.getId(), pageRequest(page, size, Sort.by(Sort.Direction.DESC, "watchTime")));
        return PageResponse.of(result.map(item -> {
            Map<String, Object> value = videoSummary(item.getVideo());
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

    private List<Long> parseTagIds(String tagIds) {
        if (tagIds == null || tagIds.isBlank()) {
            return List.of();
        }
        try {
            return java.util.Arrays.stream(tagIds.split(","))
                    .map(String::trim)
                    .filter(value -> !value.isEmpty())
                    .map(Long::valueOf)
                    .distinct()
                    .toList();
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("标签参数不合法");
        }
    }

    private Set<VideoTag> resolveTags(List<Long> tagIds) {
        if (tagIds == null || tagIds.isEmpty()) {
            return new LinkedHashSet<>();
        }
        List<Long> distinctIds = tagIds.stream().filter(Objects::nonNull).distinct().toList();
        if (distinctIds.isEmpty()) {
            return new LinkedHashSet<>();
        }
        if (distinctIds.size() > MAX_TAGS) {
            throw new IllegalArgumentException("每个视频最多选择" + MAX_TAGS + "个标签");
        }
        List<VideoTag> tags = tagRepository.findAllByIdInAndStatus(distinctIds, 1);
        if (tags.size() != distinctIds.size()) {
            throw new IllegalArgumentException("包含不存在或已禁用的标签");
        }
        return new LinkedHashSet<>(tags);
    }

    private void requireActiveTag(Long tagId) {
        if (tagRepository.findById(tagId).filter(tag -> tag.getStatus() == 1).isEmpty()) {
            throw new IllegalArgumentException("视频标签不存在或已禁用");
        }
    }

    private Set<Long> ids(Set<VideoTag> tags) {
        return tags.stream().map(VideoTag::getId).collect(java.util.stream.Collectors.toSet());
    }

    private Set<Long> activeTagIds(Set<VideoTag> tags) {
        return tags.stream().filter(tag -> tag.getStatus() == 1).map(VideoTag::getId)
                .collect(java.util.stream.Collectors.toSet());
    }

    private void refreshUseCount(Long tagId) {
        Long count = videoRepository.countByTagsIdAndStatus(tagId, 1);
        tagRepository.updateUseCount(tagId, count);
    }

    public void refreshTagUsage(Video video) {
        video.getTags().forEach(tag -> refreshUseCount(tag.getId()));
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

    public Map<String, Object> videoSummary(Video video) {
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
        Map<String, Object> result = videoSummary(video);
        result.put("description", video.getDescription());
        result.put("videoUrl", video.getVideoUrl());
        result.put("duration", video.getDuration());
        result.put("tags", tagViews(video));
        return result;
    }

    public List<Map<String, Object>> tagViews(Video video) {
        return video.getTags().stream()
                .filter(tag -> tag.getStatus() == 1)
                .sorted(java.util.Comparator.comparing(tag -> tag.getId()))
                .map(tag -> Map.<String, Object>of("id", tag.getId(), "name", tag.getName()))
                .toList();
    }
}
