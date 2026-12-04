package com.bilimini.repository;

import com.bilimini.entity.VideoCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface VideoCategoryRepository extends JpaRepository<VideoCategory, Long> {
    List<VideoCategory> findAllByStatusOrderBySortOrderAsc(Integer status);
}

