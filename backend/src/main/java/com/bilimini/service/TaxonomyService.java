package com.bilimini.service;

import com.bilimini.config.NotFoundException;
import com.bilimini.dto.TaxonomyRequest;
import com.bilimini.entity.User;
import com.bilimini.entity.VideoCategory;
import com.bilimini.entity.VideoTag;
import com.bilimini.repository.VideoCategoryRepository;
import com.bilimini.repository.VideoTagRepository;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class TaxonomyService {
    private final VideoCategoryRepository categoryRepository;
    private final VideoTagRepository tagRepository;
    private final AuditService auditService;

    public TaxonomyService(VideoCategoryRepository categoryRepository,
                           VideoTagRepository tagRepository,
                           AuditService auditService) {
        this.categoryRepository = categoryRepository;
        this.tagRepository = tagRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> categories() {
        return categoryRepository.findAll().stream()
                .sorted(java.util.Comparator.comparing(VideoCategory::getSortOrder)
                        .thenComparing(VideoCategory::getId))
                .map(category -> {
                    Map<String, Object> value = new LinkedHashMap<>();
                    value.put("id", category.getId());
                    value.put("name", category.getName());
                    value.put("status", category.getStatus());
                    value.put("sortOrder", category.getSortOrder());
                    return value;
                })
                .toList();
    }

    @Transactional
    @CacheEvict(cacheNames = "categories", allEntries = true)
    public Map<String, Object> createCategory(User admin, TaxonomyRequest request) {
        String name = request.name().trim();
        if (categoryRepository.findAll().stream().anyMatch(item -> item.getName().equals(name))) {
            throw new IllegalArgumentException("分类名称已存在");
        }
        VideoCategory category = new VideoCategory();
        category.setName(name);
        category.setStatus(1);
        category.setSortOrder(request.sortOrder() == null ? 0 : request.sortOrder());
        category = categoryRepository.save(category);
        auditService.record(admin, "CATEGORY_CREATE", "CATEGORY", category.getId(), name);
        return Map.of("id", category.getId(), "name", category.getName(),
                "status", category.getStatus(), "sortOrder", category.getSortOrder());
    }

    @Transactional
    @CacheEvict(cacheNames = "categories", allEntries = true)
    public Map<String, Object> updateCategory(User admin, Long id, TaxonomyRequest request) {
        VideoCategory category = categoryRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("分类不存在"));
        String name = request.name().trim();
        if (categoryRepository.findAll().stream()
                .anyMatch(item -> !item.getId().equals(id) && item.getName().equals(name))) {
            throw new IllegalArgumentException("分类名称已存在");
        }
        category.setName(name);
        if (request.status() != null) {
            if (request.status() != 0 && request.status() != 1) {
                throw new IllegalArgumentException("分类状态只能是0或1");
            }
            category.setStatus(request.status());
        }
        if (request.sortOrder() != null) {
            category.setSortOrder(request.sortOrder());
        }
        categoryRepository.save(category);
        auditService.record(admin, "CATEGORY_UPDATE", "CATEGORY", id,
                name + "，status=" + category.getStatus() + "，sort=" + category.getSortOrder());
        return Map.of("id", category.getId(), "name", category.getName(),
                "status", category.getStatus(), "sortOrder", category.getSortOrder());
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> tags() {
        return tagRepository.findAll().stream()
                .sorted(java.util.Comparator.comparing(VideoTag::getId))
                .map(tag -> {
                    Map<String, Object> value = new LinkedHashMap<>();
                    value.put("id", tag.getId());
                    value.put("name", tag.getName());
                    value.put("status", tag.getStatus());
                    value.put("useCount", tag.getUseCount());
                    return value;
                })
                .toList();
    }

    @Transactional
    @CacheEvict(cacheNames = "tags", allEntries = true)
    public Map<String, Object> createTag(User admin, TaxonomyRequest request) {
        String name = request.name().trim();
        if (tagRepository.findByName(name).isPresent()) {
            throw new IllegalArgumentException("标签名称已存在");
        }
        VideoTag tag = new VideoTag();
        tag.setName(name);
        tag.setStatus(1);
        tag = tagRepository.save(tag);
        auditService.record(admin, "TAG_CREATE", "TAG", tag.getId(), name);
        return Map.of("id", tag.getId(), "name", tag.getName(), "status", tag.getStatus(),
                "useCount", tag.getUseCount());
    }

    @Transactional
    @CacheEvict(cacheNames = "tags", allEntries = true)
    public Map<String, Object> updateTag(User admin, Long id, TaxonomyRequest request) {
        VideoTag tag = tagRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("标签不存在"));
        String name = request.name().trim();
        tagRepository.findByName(name)
                .filter(item -> !item.getId().equals(id))
                .ifPresent(item -> {
                    throw new IllegalArgumentException("标签名称已存在");
                });
        tag.setName(name);
        if (request.status() != null) {
            if (request.status() != 0 && request.status() != 1) {
                throw new IllegalArgumentException("标签状态只能是0或1");
            }
            tag.setStatus(request.status());
        }
        tagRepository.save(tag);
        auditService.record(admin, "TAG_UPDATE", "TAG", id, name + "，status=" + tag.getStatus());
        return Map.of("id", tag.getId(), "name", tag.getName(), "status", tag.getStatus(),
                "useCount", tag.getUseCount());
    }
}
