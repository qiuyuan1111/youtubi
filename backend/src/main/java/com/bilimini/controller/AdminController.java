package com.bilimini.controller;

import com.bilimini.config.CurrentUser;
import com.bilimini.dto.AdminStatusRequest;
import com.bilimini.dto.PageResponse;
import com.bilimini.dto.TaxonomyRequest;
import com.bilimini.entity.User;
import com.bilimini.service.AdminService;
import com.bilimini.service.AuditService;
import com.bilimini.service.DanmakuService;
import com.bilimini.service.MediaService;
import com.bilimini.service.TaxonomyService;
import com.bilimini.service.VideoService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final AdminService adminService;
    private final VideoService videoService;
    private final TaxonomyService taxonomyService;
    private final AuditService auditService;
    private final DanmakuService danmakuService;
    private final MediaService mediaService;

    public AdminController(AdminService adminService,
                           VideoService videoService,
                           TaxonomyService taxonomyService,
                           AuditService auditService,
                           DanmakuService danmakuService,
                           MediaService mediaService) {
        this.adminService = adminService;
        this.videoService = videoService;
        this.taxonomyService = taxonomyService;
        this.auditService = auditService;
        this.danmakuService = danmakuService;
        this.mediaService = mediaService;
    }

    @GetMapping("/dashboard")
    public Map<String, Object> dashboard(@CurrentUser(admin = true) User admin) {
        return adminService.dashboard();
    }

    @GetMapping("/users")
    public PageResponse<Map<String, Object>> users(
            @CurrentUser(admin = true) User admin,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return adminService.users(page, size);
    }

    @PatchMapping("/users/{id}/status")
    public ResponseEntity<Void> changeUserStatus(
            @PathVariable Long id,
            @Valid @RequestBody AdminStatusRequest request,
            @CurrentUser(admin = true) User administrator) {
        adminService.changeUserStatus(id, request.status(), administrator);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/videos")
    public PageResponse<Map<String, Object>> videos(
            @CurrentUser(admin = true) User admin,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return adminService.videos(page, size);
    }

    @PatchMapping("/videos/{id}/status")
    public ResponseEntity<Void> changeVideoStatus(
            @PathVariable Long id,
            @Valid @RequestBody AdminStatusRequest request,
            @CurrentUser(admin = true) User admin) {
        adminService.changeVideoStatus(id, request.status(), admin);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/videos/{id}")
    public ResponseEntity<Void> deleteVideo(
            @PathVariable Long id,
            @CurrentUser(admin = true) User admin) {
        videoService.delete(id, admin);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/comments")
    public PageResponse<Map<String, Object>> comments(
            @CurrentUser(admin = true) User admin,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return adminService.comments(page, size);
    }

    @PatchMapping("/comments/{id}/status")
    public ResponseEntity<Void> changeCommentStatus(
            @PathVariable Long id,
            @Valid @RequestBody AdminStatusRequest request,
            @CurrentUser(admin = true) User admin) {
        adminService.changeCommentStatus(id, request.status(), admin);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/videos/{id}/media/retry")
    public ResponseEntity<Void> retryMedia(
            @PathVariable Long id,
            @CurrentUser(admin = true) User admin) {
        mediaService.retry(admin, id);
        return ResponseEntity.accepted().build();
    }

    @GetMapping("/categories")
    public List<Map<String, Object>> categories(@CurrentUser(admin = true) User admin) {
        return taxonomyService.categories();
    }

    @PostMapping("/categories")
    public ResponseEntity<Map<String, Object>> createCategory(
            @CurrentUser(admin = true) User admin,
            @Valid @RequestBody TaxonomyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(taxonomyService.createCategory(admin, request));
    }

    @PutMapping("/categories/{id}")
    public Map<String, Object> updateCategory(
            @PathVariable Long id,
            @CurrentUser(admin = true) User admin,
            @Valid @RequestBody TaxonomyRequest request) {
        return taxonomyService.updateCategory(admin, id, request);
    }

    @GetMapping("/tags")
    public List<Map<String, Object>> tags(@CurrentUser(admin = true) User admin) {
        return taxonomyService.tags();
    }

    @PostMapping("/tags")
    public ResponseEntity<Map<String, Object>> createTag(
            @CurrentUser(admin = true) User admin,
            @Valid @RequestBody TaxonomyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(taxonomyService.createTag(admin, request));
    }

    @PutMapping("/tags/{id}")
    public Map<String, Object> updateTag(
            @PathVariable Long id,
            @CurrentUser(admin = true) User admin,
            @Valid @RequestBody TaxonomyRequest request) {
        return taxonomyService.updateTag(admin, id, request);
    }

    @GetMapping("/danmaku")
    public PageResponse<Map<String, Object>> danmaku(
            @CurrentUser(admin = true) User admin,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return danmakuService.adminList(page, size);
    }

    @PatchMapping("/danmaku/{id}/status")
    public ResponseEntity<Void> changeDanmakuStatus(
            @PathVariable Long id,
            @Valid @RequestBody AdminStatusRequest request,
            @CurrentUser(admin = true) User admin) {
        danmakuService.changeStatus(admin, id, request.status());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/audit-logs")
    public PageResponse<Map<String, Object>> auditLogs(
            @CurrentUser(admin = true) User admin,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return auditService.list(page, size);
    }
}
