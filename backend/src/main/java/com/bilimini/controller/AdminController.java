package com.bilimini.controller;

import com.bilimini.config.CurrentUser;
import com.bilimini.dto.AdminStatusRequest;
import com.bilimini.dto.PageResponse;
import com.bilimini.entity.User;
import com.bilimini.service.AdminService;
import com.bilimini.service.VideoService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final AdminService adminService;
    private final VideoService videoService;

    public AdminController(AdminService adminService, VideoService videoService) {
        this.adminService = adminService;
        this.videoService = videoService;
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
        adminService.changeCommentStatus(id, request.status());
        return ResponseEntity.noContent().build();
    }
}
