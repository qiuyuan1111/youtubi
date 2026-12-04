package com.bilimini.repository;

import com.bilimini.entity.VideoComment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface VideoCommentRepository extends JpaRepository<VideoComment, Long> {
    @Override
    @EntityGraph(attributePaths = {"user", "video"})
    Page<VideoComment> findAll(Pageable pageable);

    @EntityGraph(attributePaths = {"user", "replyToUser", "replyToComment"})
    Page<VideoComment> findByVideoIdAndStatusAndParentIsNull(Long videoId, Integer status, Pageable pageable);

    @EntityGraph(attributePaths = {"user", "replyToUser", "replyToComment"})
    Page<VideoComment> findByParentIdAndStatus(Long parentId, Integer status, Pageable pageable);

    long countByParentIdAndStatus(Long parentId, Integer status);

    @Query("select c.parent.id, count(c) from VideoComment c where c.parent.id in :parentIds and c.status = 1 group by c.parent.id")
    List<Object[]> countRepliesByParentIds(@Param("parentIds") List<Long> parentIds);

    @EntityGraph(attributePaths = {"parent", "replyToComment"})
    List<VideoComment> findByVideoId(Long videoId);

    long countByStatus(Integer status);

    @Modifying(flushAutomatically = true)
    @Query("update VideoComment c set c.parent = null where c.video.id = :videoId and c.parent is not null")
    void detachReplies(@Param("videoId") Long videoId);

    @Modifying(flushAutomatically = true)
    @Query("update VideoComment c set c.replyToComment = null where c.video.id = :videoId and c.replyToComment is not null")
    void detachReplyTargets(@Param("videoId") Long videoId);

    @Modifying(flushAutomatically = true)
    @Query("delete from VideoComment c where c.video.id = :videoId")
    void deleteByVideoId(@Param("videoId") Long videoId);
}
