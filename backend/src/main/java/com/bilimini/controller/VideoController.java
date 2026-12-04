package com.bilimini.controller;

import com.bilimini.config.CurrentUser;
import com.bilimini.dto.PageResponse;
import com.bilimini.dto.ProgressRequest;
import com.bilimini.dto.UpdateTagsRequest;
import com.bilimini.dto.UpdateVideoRequest;
import com.bilimini.entity.User;
import com.bilimini.service.VideoService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api")
public class VideoController {
    private final VideoService videoService;

    public VideoController(VideoService videoService) {
        this.videoService = videoService;
    }

    @GetMapping("/categories")
    public List<Map<String, Object>> categories() {
        return videoService.categories();
    }

    @GetMapping("/videos")
    public PageResponse<Map<String, Object>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Long tagId,
            @RequestParam(defaultValue = "latest") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size) {
        return videoService.list(keyword, categoryId, tagId, sort, page, size);
    }

    @GetMapping("/videos/{id}")
    public Map<String, Object> detail(
            @PathVariable Long id,
            @CurrentUser(required = false) User viewer) {
        return videoService.detail(id, Optional.ofNullable(viewer));
    }

    @GetMapping("/videos/{id}/media")
    public Map<String, Object> media(
            @PathVariable Long id,
            @CurrentUser(required = false) User viewer) {
        return videoService.mediaStatus(id, Optional.ofNullable(viewer));
    }

    @PostMapping(value = "/videos", consumes = "multipart/form-data")
    public ResponseEntity<Map<String, Object>> upload(
            @CurrentUser User user,
            @RequestParam String title,
            @RequestParam(required = false) String description,
            @RequestParam Long categoryId,
            @RequestParam(required = false) String tagIds,
            @RequestPart("video") MultipartFile video,
            @RequestPart(value = "cover", required = false) MultipartFile cover) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(videoService.upload(user, title, description, categoryId, tagIds, video, cover));
    }

    @PutMapping("/videos/{id}")
    public Map<String, Object> update(
            @PathVariable Long id,
            @CurrentUser User user,
            @Valid @RequestBody UpdateVideoRequest request) {
        return videoService.update(id, user, request);
    }

    @PutMapping("/videos/{id}/tags")
    public Map<String, Object> updateTags(
            @PathVariable Long id,
            @CurrentUser User user,
            @Valid @RequestBody UpdateTagsRequest request) {
        return videoService.updateTags(id, user, request.tagIds());
    }

    @DeleteMapping("/videos/{id}")
    public ResponseEntity<Void> delete(
            @PathVariable Long id,
            @CurrentUser User user) {
        videoService.delete(id, user);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/videos/{id}/progress")
    public ResponseEntity<Void> updateProgress(
            @PathVariable Long id,
            @Valid @RequestBody ProgressRequest request,
            @CurrentUser User user) {
        videoService.updateProgress(user, id, request.progress());
        return ResponseEntity.noContent().build();
    }
}
