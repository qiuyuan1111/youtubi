package com.bilimini.repository;

import com.bilimini.entity.Danmaku;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface DanmakuRepository extends JpaRepository<Danmaku, Long> {
    @Query("select d from Danmaku d where d.video.id = :videoId and d.status = 1 "
            + "and d.timeSeconds >= :start and d.timeSeconds <= :end order by d.timeSeconds asc")
    List<Danmaku> findVisibleInWindow(@Param("videoId") Long videoId,
                                      @Param("start") Double start,
                                      @Param("end") Double end);

    long countByUserIdAndVideoIdAndCreateTimeAfter(Long userId, Long videoId, LocalDateTime after);

    Optional<Danmaku> findByIdAndVideoId(Long id, Long videoId);

    @EntityGraph(attributePaths = {"user", "video"})
    @Query(value = "select d from Danmaku d order by d.createTime desc",
            countQuery = "select count(d) from Danmaku d")
    org.springframework.data.domain.Page<Danmaku> findForAdmin(org.springframework.data.domain.Pageable pageable);

    @Modifying(flushAutomatically = true)
    @Query("delete from Danmaku d where d.video.id = :videoId")
    void deleteByVideoId(@Param("videoId") Long videoId);
}
