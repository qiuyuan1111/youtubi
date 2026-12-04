package com.bilimini.repository;

import com.bilimini.entity.VideoTag;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface VideoTagRepository extends JpaRepository<VideoTag, Long> {
    List<VideoTag> findAllByStatusOrderByIdAsc(Integer status);

    List<VideoTag> findAllByIdInAndStatus(Collection<Long> ids, Integer status);

    Optional<VideoTag> findByName(String name);

    @Modifying(flushAutomatically = true)
    @Query("update VideoTag t set t.useCount = :count where t.id = :id")
    void updateUseCount(@Param("id") Long id, @Param("count") Long count);
}
