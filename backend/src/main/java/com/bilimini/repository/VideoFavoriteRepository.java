package com.bilimini.repository;

import com.bilimini.entity.VideoFavorite;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface VideoFavoriteRepository extends JpaRepository<VideoFavorite, Long> {
    Optional<VideoFavorite> findByUserIdAndVideoId(Long userId, Long videoId);

    @Query("select f.video.id from VideoFavorite f where f.user.id = :userId")
    List<Long> findVideoIdsByUserId(@Param("userId") Long userId);

    @EntityGraph(attributePaths = {"video", "video.user", "video.category"})
    @Query(value = "select f from VideoFavorite f where f.user.id = :userId and f.video.status = 1",
            countQuery = "select count(f) from VideoFavorite f where f.user.id = :userId and f.video.status = 1")
    Page<VideoFavorite> findPublishedByUserId(@Param("userId") Long userId, Pageable pageable);

    @Modifying(flushAutomatically = true)
    @Query("delete from VideoFavorite f where f.video.id = :videoId")
    void deleteByVideoId(@Param("videoId") Long videoId);
}
