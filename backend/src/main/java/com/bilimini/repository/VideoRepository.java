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
    Page<Video> findByStatusAndTitleContainingIgnoreCase(Integer status, String title, Pageable pageable);

    @EntityGraph(attributePaths = {"user", "category"})
    Page<Video> findByStatusAndCategoryId(Integer status, Long categoryId, Pageable pageable);

    @EntityGraph(attributePaths = {"user", "category"})
    Page<Video> findByStatusAndCategoryIdAndTitleContainingIgnoreCase(
            Integer status, Long categoryId, String title, Pageable pageable);

    @EntityGraph(attributePaths = {"user", "category"})
    Page<Video> findByUserId(Long userId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Video v where v.id = :id")
    Optional<Video> findByIdForUpdate(@Param("id") Long id);

    long countByStatus(Integer status);

    @Modifying(flushAutomatically = true)
    @Query("update Video v set v.viewCount = v.viewCount + 1 where v.id = :id")
    void incrementViewCount(@Param("id") Long id);

    @Query("select v.viewCount from Video v where v.id = :id")
    Long findViewCountById(@Param("id") Long id);
}
