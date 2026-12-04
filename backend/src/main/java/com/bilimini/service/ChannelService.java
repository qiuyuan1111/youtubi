package com.bilimini.service;

import com.bilimini.config.NotFoundException;
import com.bilimini.dto.PageResponse;
import com.bilimini.entity.User;
import com.bilimini.entity.UserFollow;
import com.bilimini.entity.Video;
import com.bilimini.repository.UserFollowRepository;
import com.bilimini.repository.UserRepository;
import com.bilimini.repository.VideoRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

@Service
public class ChannelService {
    private final UserRepository userRepository;
    private final UserFollowRepository followRepository;
    private final VideoRepository videoRepository;
    private final VideoService videoService;
    private final NotificationService notificationService;
    private final FollowWriter followWriter;

    public ChannelService(
            UserRepository userRepository,
            UserFollowRepository followRepository,
            VideoRepository videoRepository,
            VideoService videoService,
            NotificationService notificationService,
            FollowWriter followWriter) {
        this.userRepository = userRepository;
        this.followRepository = followRepository;
        this.videoRepository = videoRepository;
        this.videoService = videoService;
        this.notificationService = notificationService;
        this.followWriter = followWriter;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> profile(Long userId, Optional<User> viewer) {
        User target = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("用户不存在"));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", target.getId());
        result.put("nickname", target.getNickname());
        result.put("avatar", target.getAvatar());
        result.put("introduction", target.getIntroduction());
        result.put("createTime", target.getCreateTime());
        result.put("videoCount", videoRepository.countByUserIdAndStatus(userId, 1));
        result.put("followerCount", followRepository.countByFollowedId(userId));
        result.put("followingCount", followRepository.countByFollowerId(userId));
        result.put("following", viewer
                .map(value -> followRepository.existsByFollowerIdAndFollowedId(value.getId(), userId))
                .orElse(false));
        result.put("self", viewer.map(value -> value.getId().equals(userId)).orElse(false));
        return result;
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> videos(Long userId, int page, int size) {
        requireUser(userId);
        Page<Video> result = videoRepository.findByUserIdAndStatus(userId, 1,
                PageRequest.of(Math.max(0, page), Math.min(Math.max(size, 1), 30),
                        Sort.by(Sort.Direction.DESC, "createTime")));
        return PageResponse.of(result.map(videoService::videoSummary));
    }

    @Transactional
    public Map<String, Object> toggleFollow(User follower, Long followedId) {
        if (follower.getId().equals(followedId)) {
            throw new IllegalArgumentException("不能关注自己");
        }
        requireUser(followedId);
        var existing = followRepository.findByFollowerIdAndFollowedId(follower.getId(), followedId);
        boolean following;
        long followerCount;
        if (existing.isPresent()) {
            followRepository.delete(existing.get());
            followRepository.flush();
            following = false;
            followerCount = followRepository.countByFollowedId(followedId);
        } else {
            boolean created;
            try {
                FollowWriter.FollowResult result = followWriter.createIfAbsent(follower.getId(), followedId);
                created = result.created();
                followerCount = result.followerCount();
            } catch (DataIntegrityViolationException exception) {
                // 并发重复关注：另一请求已经写入，唯一键冲突按已关注处理
                created = false;
                followerCount = followWriter.countFollowers(followedId);
            }
            following = true;
            if (created) {
                try {
                    notificationService.create(followedId, follower.getId(),
                            "FOLLOW", "USER", follower.getId(), follower.getNickname() + " 关注了你");
                } catch (RuntimeException ignored) {
                    // 通知创建失败不影响关注本身
                }
            }
        }
        return Map.of("following", following, "followerCount", followerCount);
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> following(User user, int page, int size) {
        Page<UserFollow> result = followRepository.findByFollowerId(user.getId(),
                PageRequest.of(Math.max(0, page), Math.min(Math.max(size, 1), 30),
                        Sort.by(Sort.Direction.DESC, "createTime")));
        return PageResponse.of(result.map(item -> followView(item.getFollowed(), item)));
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> followers(User user, int page, int size) {
        Page<UserFollow> result = followRepository.findByFollowedId(user.getId(),
                PageRequest.of(Math.max(0, page), Math.min(Math.max(size, 1), 30),
                        Sort.by(Sort.Direction.DESC, "createTime")));
        return PageResponse.of(result.map(item -> followView(item.getFollower(), item)));
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> feed(User user, int page, int size) {
        Page<Video> result = videoRepository.findFollowingFeed(user.getId(),
                PageRequest.of(Math.max(0, page), Math.min(Math.max(size, 1), 30),
                        Sort.by(Sort.Direction.DESC, "createTime")));
        return PageResponse.of(result.map(videoService::videoSummary));
    }

    private User requireUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("用户不存在"));
    }

    private Map<String, Object> followView(User user, UserFollow relation) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", user.getId());
        result.put("nickname", user.getNickname());
        result.put("avatar", user.getAvatar());
        result.put("introduction", user.getIntroduction());
        result.put("followedAt", relation.getCreateTime());
        return result;
    }
}
