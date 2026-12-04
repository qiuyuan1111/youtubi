package com.bilimini.service;

import com.bilimini.config.ForbiddenException;
import com.bilimini.config.NotFoundException;
import com.bilimini.dto.CommentRequest;
import com.bilimini.dto.PageResponse;
import com.bilimini.entity.User;
import com.bilimini.entity.Video;
import com.bilimini.entity.VideoComment;
import com.bilimini.entity.VideoFavorite;
import com.bilimini.entity.VideoLike;
import com.bilimini.repository.VideoCommentRepository;
import com.bilimini.repository.VideoFavoriteRepository;
import com.bilimini.repository.VideoLikeRepository;
import com.bilimini.repository.VideoRepository;
import org.springframework.data.domain.Page;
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
public class InteractionService {
    private final VideoRepository videoRepository;
    private final VideoLikeRepository likeRepository;
    private final VideoFavoriteRepository favoriteRepository;
    private final VideoCommentRepository commentRepository;

    public InteractionService(
            VideoRepository videoRepository,
            VideoLikeRepository likeRepository,
            VideoFavoriteRepository favoriteRepository,
            VideoCommentRepository commentRepository) {
        this.videoRepository = videoRepository;
        this.likeRepository = likeRepository;
        this.favoriteRepository = favoriteRepository;
        this.commentRepository = commentRepository;
    }

    @Transactional
    public Map<String, Object> toggleLike(User user, Long videoId) {
        Video video = videoForUpdate(videoId);
        var existing = likeRepository.findByUserIdAndVideoId(user.getId(), videoId);
        boolean liked;
        if (existing.isPresent()) {
            likeRepository.delete(existing.get());
            video.setLikeCount(Math.max(0, video.getLikeCount() - 1));
            liked = false;
        } else {
            VideoLike like = new VideoLike();
            like.setUser(user);
            like.setVideo(video);
            likeRepository.save(like);
            video.setLikeCount(video.getLikeCount() + 1);
            liked = true;
        }
        videoRepository.save(video);
        return Map.of("liked", liked, "likeCount", video.getLikeCount());
    }

    @Transactional
    public Map<String, Object> toggleFavorite(User user, Long videoId) {
        Video video = videoForUpdate(videoId);
        var existing = favoriteRepository.findByUserIdAndVideoId(user.getId(), videoId);
        boolean favorited;
        if (existing.isPresent()) {
            favoriteRepository.delete(existing.get());
            video.setFavoriteCount(Math.max(0, video.getFavoriteCount() - 1));
            favorited = false;
        } else {
            VideoFavorite favorite = new VideoFavorite();
            favorite.setUser(user);
            favorite.setVideo(video);
            favoriteRepository.save(favorite);
            video.setFavoriteCount(video.getFavoriteCount() + 1);
            favorited = true;
        }
        videoRepository.save(video);
        return Map.of("favorited", favorited, "favoriteCount", video.getFavoriteCount());
    }

    @Transactional
    public Map<String, Object> addComment(User user, Long videoId, CommentRequest request) {
        Video video = videoForUpdate(videoId);
        VideoComment comment = new VideoComment();
        comment.setVideo(video);
        comment.setUser(user);
        comment.setContent(request.content().trim());
        if (request.parentId() != null) {
            VideoComment parent = commentRepository.findById(request.parentId())
                    .orElseThrow(() -> new IllegalArgumentException("父评论不存在"));
            if (!parent.getVideo().getId().equals(videoId)) {
                throw new IllegalArgumentException("父评论不属于当前视频");
            }
            if (parent.getStatus() != 1) {
                throw new IllegalArgumentException("父评论已隐藏，无法回复");
            }
            comment.setParent(parent);
        }
        comment = commentRepository.save(comment);
        video.setCommentCount(video.getCommentCount() + 1);
        videoRepository.save(video);
        return commentView(comment);
    }

    @Transactional
    public void deleteComment(User user, Long videoId, Long commentId) {
        Video video = videoForUpdate(videoId);
        VideoComment target = commentRepository.findById(commentId)
                .orElseThrow(() -> new NotFoundException("评论不存在"));
        if (!target.getVideo().getId().equals(videoId)) {
            throw new IllegalArgumentException("评论不属于当前视频");
        }
        boolean owner = target.getUser().getId().equals(user.getId());
        if (!owner && !"ADMIN".equals(user.getRole())) {
            throw new ForbiddenException("无权删除该评论");
        }

        List<VideoComment> comments = commentRepository.findByVideoId(videoId);
        Set<Long> removedIds = new HashSet<>();
        removedIds.add(commentId);
        boolean changed = true;
        while (changed) {
            changed = false;
            for (VideoComment comment : comments) {
                if (comment.getParent() != null
                        && removedIds.contains(comment.getParent().getId())
                        && removedIds.add(comment.getId())) {
                    changed = true;
                }
            }
        }

        List<VideoComment> changedComments = new ArrayList<>();
        for (VideoComment comment : comments) {
            if (removedIds.contains(comment.getId()) && comment.getStatus() == 1) {
                comment.setStatus(0);
                changedComments.add(comment);
            }
        }
        if (!changedComments.isEmpty()) {
            commentRepository.saveAll(changedComments);
            video.setCommentCount(Math.max(0, video.getCommentCount() - changedComments.size()));
            videoRepository.save(video);
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> comments(Long videoId, int page, int size, User viewer) {
        Video video = videoRepository.findById(videoId)
                .orElseThrow(() -> new NotFoundException("视频不存在"));
        boolean owner = viewer != null && viewer.getId().equals(video.getUser().getId());
        boolean admin = viewer != null && "ADMIN".equals(viewer.getRole());
        if (video.getStatus() != 1 && !owner && !admin) {
            throw new NotFoundException("视频不存在");
        }
        PageRequest pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(size, 1), 30),
                Sort.by(Sort.Direction.DESC, "createTime"));
        Page<VideoComment> result = commentRepository.findByVideoIdAndStatus(videoId, 1, pageable);
        return PageResponse.of(result.map(this::commentView));
    }

    private Video videoForUpdate(Long id) {
        Video video = videoRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("视频不存在"));
        if (video.getStatus() != 1) {
            throw new IllegalArgumentException("视频暂不可用");
        }
        return video;
    }

    private Map<String, Object> commentView(VideoComment comment) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", comment.getId());
        result.put("userId", comment.getUser().getId());
        result.put("nickname", comment.getUser().getNickname());
        result.put("avatar", comment.getUser().getAvatar());
        result.put("parentId", comment.getParent() == null ? null : comment.getParent().getId());
        result.put("content", comment.getContent());
        result.put("createTime", comment.getCreateTime());
        return result;
    }
}
