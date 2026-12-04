package com.bilimini.service;

import com.bilimini.dto.PageResponse;
import com.bilimini.entity.User;
import com.bilimini.entity.Video;
import com.bilimini.entity.VideoTag;
import com.bilimini.repository.UserFollowRepository;
import com.bilimini.repository.VideoFavoriteRepository;
import com.bilimini.repository.VideoLikeRepository;
import com.bilimini.repository.VideoRepository;
import com.bilimini.repository.WatchHistoryRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Service
public class RecommendationService {
    private static final int CANDIDATE_LIMIT = 300;

    private static final Map<String, String> REASON_TEXT = Map.of(
            "popularity", "热门视频",
            "freshness", "最新发布",
            "category", "符合分类偏好",
            "tag", "兴趣标签相近",
            "followed", "关注的作者");

    private final VideoRepository videoRepository;
    private final VideoLikeRepository likeRepository;
    private final VideoFavoriteRepository favoriteRepository;
    private final WatchHistoryRepository historyRepository;
    private final UserFollowRepository followRepository;
    private final VideoService videoService;

    public RecommendationService(
            VideoRepository videoRepository,
            VideoLikeRepository likeRepository,
            VideoFavoriteRepository favoriteRepository,
            WatchHistoryRepository historyRepository,
            UserFollowRepository followRepository,
            VideoService videoService) {
        this.videoRepository = videoRepository;
        this.likeRepository = likeRepository;
        this.favoriteRepository = favoriteRepository;
        this.historyRepository = historyRepository;
        this.followRepository = followRepository;
        this.videoService = videoService;
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> recommend(Optional<User> viewer, int page, int size) {
        List<Long> candidateIds = videoRepository.findRecommendationCandidateIds(
                PageRequest.of(0, CANDIDATE_LIMIT));
        List<Video> candidates = candidateIds.isEmpty()
                ? List.of()
                : videoRepository.findAllWithTagsByIdIn(candidateIds);
        Map<Long, Double> categoryWeights = new HashMap<>();
        Map<Long, Double> tagWeights = new HashMap<>();
        Set<Long> followedAuthors = new HashSet<>();
        Set<Long> interactedVideoIds = new HashSet<>();

        Long viewerId = viewer.map(User::getId).orElse(null);
        if (viewerId != null) {
            List<Long> liked = likeRepository.findVideoIdsByUserId(viewerId);
            List<Long> favorited = favoriteRepository.findVideoIdsByUserId(viewerId);
            List<Long> watched = historyRepository.findVideoIdsByUserId(viewerId);
            followedAuthors.addAll(followRepository.findFollowedIds(viewerId));

            Set<Long> interactionIds = new HashSet<>();
            interactionIds.addAll(liked);
            interactionIds.addAll(favorited);
            interactionIds.addAll(watched);
            interactedVideoIds.addAll(interactionIds);

            List<Video> interacted = interactionIds.isEmpty()
                    ? List.of()
                    : videoRepository.findAllWithTagsByIdIn(interactionIds);
            Map<Long, Video> interactedById = new HashMap<>();
            interacted.forEach(video -> interactedById.put(video.getId(), video));

            accumulatePreferences(interactedById, watched, 1.0, categoryWeights, tagWeights);
            accumulatePreferences(interactedById, liked, 2.0, categoryWeights, tagWeights);
            accumulatePreferences(interactedById, favorited, 3.0, categoryWeights, tagWeights);
        }

        LocalDateTime now = LocalDateTime.now();
        List<ScoredVideo> scored = new ArrayList<>();
        for (Video video : candidates) {
            scored.add(score(video, now, categoryWeights, tagWeights,
                    followedAuthors, interactedVideoIds, viewerId));
        }
        scored.sort(Comparator.comparingDouble(ScoredVideo::score).reversed()
                .thenComparing(item -> item.video().getCreateTime(), Comparator.reverseOrder()));

        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(size, 1), 30);
        int from = Math.min(safePage * safeSize, scored.size());
        int to = Math.min(from + safeSize, scored.size());
        List<Map<String, Object>> content = scored.subList(from, to).stream()
                .map(item -> {
                    Map<String, Object> summary = videoService.videoSummary(item.video());
                    summary.put("reason", item.reason());
                    return summary;
                })
                .toList();
        int totalPages = scored.isEmpty() ? 0 : (int) Math.ceil(scored.size() / (double) safeSize);
        return new PageResponse<>(content, safePage, totalPages, scored.size());
    }

    private void accumulatePreferences(Map<Long, Video> interactedById,
                                       List<Long> ids,
                                       double weight,
                                       Map<Long, Double> categoryWeights,
                                       Map<Long, Double> tagWeights) {
        for (Long id : ids) {
            Video video = interactedById.get(id);
            if (video == null) {
                continue;
            }
            categoryWeights.merge(video.getCategory().getId(), weight, Double::sum);
            for (VideoTag tag : video.getTags()) {
                tagWeights.merge(tag.getId(), weight, Double::sum);
            }
        }
    }

    private ScoredVideo score(Video video,
                              LocalDateTime now,
                              Map<Long, Double> categoryWeights,
                              Map<Long, Double> tagWeights,
                              Set<Long> followedAuthors,
                              Set<Long> interactedVideoIds,
                              Long viewerId) {
        if (viewerId != null && viewerId.equals(video.getUser().getId())) {
            return new ScoredVideo(video, -1000, "");
        }
        Map<String, Double> components = new LinkedHashMap<>();
        components.put("popularity", Math.log10(1 + nullSafe(video.getViewCount())) * 1.2
                + Math.log10(1 + nullSafe(video.getLikeCount()) * 3
                + nullSafe(video.getFavoriteCount()) * 4
                + nullSafe(video.getCommentCount()) * 2) * 1.5);
        long ageHours = Math.max(0, Duration.between(video.getCreateTime(), now).toHours());
        components.put("freshness", 2.0 * Math.exp(-ageHours / (24.0 * 30)));

        double categoryWeight = categoryWeights.getOrDefault(video.getCategory().getId(), 0.0);
        if (categoryWeight > 0) {
            components.put("category", Math.min(categoryWeight, 12) * 0.6);
        }
        double tagScore = 0;
        for (VideoTag tag : video.getTags()) {
            tagScore += tagWeights.getOrDefault(tag.getId(), 0.0);
        }
        if (tagScore > 0) {
            components.put("tag", Math.min(tagScore, 18) * 0.35);
        }
        if (followedAuthors.contains(video.getUser().getId())) {
            components.put("followed", 3.0);
        }

        double score = 0;
        String dominant = "popularity";
        for (Map.Entry<String, Double> entry : components.entrySet()) {
            score += entry.getValue();
            if (entry.getValue() > components.get(dominant)) {
                dominant = entry.getKey();
            }
        }
        if (interactedVideoIds.contains(video.getId())) {
            score -= 1.2;
        }
        return new ScoredVideo(video, score, REASON_TEXT.getOrDefault(dominant, "热门视频"));
    }

    private long nullSafe(Long value) {
        return value == null ? 0 : value;
    }

    private record ScoredVideo(Video video, double score, String reason) {
    }
}
