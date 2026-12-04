package com.bilimini.repository;

import com.bilimini.entity.UserFollow;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserFollowRepository extends JpaRepository<UserFollow, Long> {
    Optional<UserFollow> findByFollowerIdAndFollowedId(Long followerId, Long followedId);

    boolean existsByFollowerIdAndFollowedId(Long followerId, Long followedId);

    long countByFollowedId(Long followedId);

    long countByFollowerId(Long followerId);

    @EntityGraph(attributePaths = {"followed"})
    Page<UserFollow> findByFollowerId(Long followerId, Pageable pageable);

    @EntityGraph(attributePaths = {"follower"})
    Page<UserFollow> findByFollowedId(Long followedId, Pageable pageable);
}
