package com.bilimini.service;

import com.bilimini.config.NotFoundException;
import com.bilimini.entity.User;
import com.bilimini.entity.UserFollow;
import com.bilimini.repository.UserFollowRepository;
import com.bilimini.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 独立事务写入关注关系：互相关注时各自插入自己的记录，由唯一键兜底并发重复关注，
 * 避免对 sys_user 行加锁后被 user_follow 外键共享锁阻塞而死锁。
 */
@Service
public class FollowWriter {
    public record FollowResult(boolean created, long followerCount) {
    }

    private final UserRepository userRepository;
    private final UserFollowRepository followRepository;

    public FollowWriter(UserRepository userRepository, UserFollowRepository followRepository) {
        this.userRepository = userRepository;
        this.followRepository = followRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public FollowResult createIfAbsent(Long followerId, Long followedId) {
        if (followRepository.findByFollowerIdAndFollowedId(followerId, followedId).isEmpty()) {
            User follower = userRepository.findById(followerId)
                    .orElseThrow(() -> new NotFoundException("用户不存在"));
            User followed = userRepository.findById(followedId)
                    .orElseThrow(() -> new NotFoundException("用户不存在"));
            UserFollow follow = new UserFollow();
            follow.setFollower(follower);
            follow.setFollowed(followed);
            followRepository.saveAndFlush(follow);
            return new FollowResult(true, followRepository.countByFollowedId(followedId));
        }
        return new FollowResult(false, followRepository.countByFollowedId(followedId));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public long countFollowers(Long followedId) {
        return followRepository.countByFollowedId(followedId);
    }
}
