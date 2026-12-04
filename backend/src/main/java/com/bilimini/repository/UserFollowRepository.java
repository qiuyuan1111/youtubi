package com.bilimini.repository;

import com.bilimini.entity.UserFollow;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserFollowRepository extends JpaRepository<UserFollow, Long> {
    Optional<UserFollow> findByFollowerIdAndFollowedId(Long followerId, Long followedId);

    @Query("select f.followed.id from UserFollow f where f.follower.id = :followerId")
    List<Long> findFollowedIds(@Param("followerId") Long followerId);

    boolean existsByFollowerIdAndFollowedId(Long followerId, Long followedId);

    long countByFollowedId(Long followedId);

    long countByFollowerId(Long followerId);

    @EntityGraph(attributePaths = {"followed"})
    Page<UserFollow> findByFollowerId(Long followerId, Pageable pageable);

    @EntityGraph(attributePaths = {"follower"})
    Page<UserFollow> findByFollowedId(Long followedId, Pageable pageable);
}
