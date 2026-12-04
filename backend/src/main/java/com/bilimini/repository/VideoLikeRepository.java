package com.bilimini.repository;

import com.bilimini.entity.VideoLike;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface VideoLikeRepository extends JpaRepository<VideoLike, Long> {
    Optional<VideoLike> findByUserIdAndVideoId(Long userId, Long videoId);

    @Query("select l.video.id from VideoLike l where l.user.id = :userId")
    List<Long> findVideoIdsByUserId(@Param("userId") Long userId);

    @Modifying(flushAutomatically = true)
    @Query("delete from VideoLike l where l.video.id = :videoId")
    void deleteByVideoId(@Param("videoId") Long videoId);
}
