package com.bilimini.repository;

import com.bilimini.entity.Video;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface VideoRepository extends JpaRepository<Video, Long> {
    @Override
    @EntityGraph(attributePaths = {"user", "category"})
    Optional<Video> findById(Long id);

    @Override
    @EntityGraph(attributePaths = {"user", "category"})
    Page<Video> findAll(Pageable pageable);

    @EntityGraph(attributePaths = {"user", "category"})
    Page<Video> findByStatus(Integer status, Pageable pageable);

    @EntityGraph(attributePaths = {"user", "category"})
    Page<Video> findByStatusAndCategoryId(Integer status, Long categoryId, Pageable pageable);

    @EntityGraph(attributePaths = {"user", "category"})
    Page<Video> findDistinctByStatusAndTagsId(Integer status, Long tagId, Pageable pageable);

    @EntityGraph(attributePaths = {"user", "category"})
    Page<Video> findByUserId(Long userId, Pageable pageable);

    @EntityGraph(attributePaths = {"user", "category"})
    Page<Video> findByUserIdAndStatus(Long userId, Integer status, Pageable pageable);

    @EntityGraph(attributePaths = {"user", "category"})
    @Query("""
            select v from Video v
            where v.status = 1
              and (:categoryId is null or v.category.id = :categoryId)
              and (:tagId is null or exists (
                    select 1 from VideoTag t where t member of v.tags and t.id = :tagId))
              and (lower(v.title) like :pattern
                or lower(v.description) like :pattern
                or lower(v.user.nickname) like :pattern
                or exists (
                    select 1 from VideoTag t2
                    where t2 member of v.tags and t2.status = 1 and lower(t2.name) like :pattern))
            """)
    Page<Video> search(@Param("categoryId") Long categoryId,
                       @Param("tagId") Long tagId,
                       @Param("pattern") String pattern,
                       Pageable pageable);

    @EntityGraph(attributePaths = {"user", "category"})
    @Query("""
            select v from Video v
            where v.status = 1
              and v.user.id in (select f.followed.id from UserFollow f where f.follower.id = :userId)
            """)
    Page<Video> findFollowingFeed(@Param("userId") Long userId, Pageable pageable);

    @Query("select v.id from Video v where v.status = 1 order by v.createTime desc")
    List<Long> findRecommendationCandidateIds(Pageable pageable);

    @EntityGraph(attributePaths = {"user", "category", "tags"})
    @Query("select distinct v from Video v where v.id in :ids")
    List<Video> findAllWithTagsByIdIn(@Param("ids") Collection<Long> ids);

    @Query("select v from Video v where v.playUrl is null")
    List<Video> findMissingPlayUrl();

    long countByTagsIdAndStatus(Long tagId, Integer status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Video v where v.id = :id")
    Optional<Video> findByIdForUpdate(@Param("id") Long id);

    long countByStatus(Integer status);

    long countByUserIdAndStatus(Long userId, Integer status);

    @Modifying(flushAutomatically = true)
    @Query("update Video v set v.viewCount = v.viewCount + 1 where v.id = :id")
    void incrementViewCount(@Param("id") Long id);

    @Query("select v.viewCount from Video v where v.id = :id")
    Long findViewCountById(@Param("id") Long id);
}
