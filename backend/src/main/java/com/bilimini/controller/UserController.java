package com.bilimini.controller;

import com.bilimini.config.CurrentUser;
import com.bilimini.dto.ChangePasswordRequest;
import com.bilimini.dto.PageResponse;
import com.bilimini.dto.UpdateProfileRequest;
import com.bilimini.entity.User;
import com.bilimini.service.AuthService;
import com.bilimini.service.UserService;
import com.bilimini.service.VideoService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/users/me")
public class UserController {
    private final AuthService authService;
    private final UserService userService;
    private final VideoService videoService;

    public UserController(AuthService authService, UserService userService, VideoService videoService) {
        this.authService = authService;
        this.userService = userService;
        this.videoService = videoService;
    }

    @GetMapping
    public Map<String, Object> me(@CurrentUser User user) {
        return authService.userView(user);
    }

    @PutMapping
    public Map<String, Object> updateProfile(
            @CurrentUser User user,
            @Valid @RequestBody UpdateProfileRequest request) {
        return authService.userView(userService.updateProfile(user, request));
    }

    @PutMapping("/password")
    public ResponseEntity<Void> changePassword(
            @CurrentUser User user,
            @Valid @RequestBody ChangePasswordRequest request) {
        userService.changePassword(user, request);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(value = "/avatar", consumes = "multipart/form-data")
    public Map<String, Object> updateAvatar(
            @CurrentUser User user,
            @RequestParam("avatar") MultipartFile avatar) {
        return authService.userView(userService.updateAvatar(user, avatar));
    }

    @GetMapping("/videos")
    public PageResponse<Map<String, Object>> videos(
            @CurrentUser User user,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return videoService.mine(user, page, size);
    }

    @GetMapping("/favorites")
    public PageResponse<Map<String, Object>> favorites(
            @CurrentUser User user,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return videoService.favorites(user, page, size);
    }

    @GetMapping("/history")
    public PageResponse<Map<String, Object>> history(
            @CurrentUser User user,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return videoService.history(user, page, size);
    }
}
