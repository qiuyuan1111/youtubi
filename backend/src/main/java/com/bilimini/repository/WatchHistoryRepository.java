package com.bilimini.repository;

import com.bilimini.entity.WatchHistory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface WatchHistoryRepository extends JpaRepository<WatchHistory, Long> {
    Optional<WatchHistory> findByUserIdAndVideoId(Long userId, Long videoId);

    @Query("select h.video.id from WatchHistory h where h.user.id = :userId")
    List<Long> findVideoIdsByUserId(@Param("userId") Long userId);

    @EntityGraph(attributePaths = {"video", "video.user", "video.category"})
    @Query(value = "select h from WatchHistory h where h.user.id = :userId and h.video.status = 1",
            countQuery = "select count(h) from WatchHistory h where h.user.id = :userId and h.video.status = 1")
    Page<WatchHistory> findPublishedByUserId(@Param("userId") Long userId, Pageable pageable);

    @Modifying(flushAutomatically = true)
    @Query("delete from WatchHistory h where h.video.id = :videoId")
    void deleteByVideoId(@Param("videoId") Long videoId);
}
