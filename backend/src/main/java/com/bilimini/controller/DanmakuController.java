package com.bilimini.controller;

import com.bilimini.config.CurrentUser;
import com.bilimini.dto.DanmakuRequest;
import com.bilimini.entity.User;
import com.bilimini.service.DanmakuService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/videos/{videoId}/danmaku")
public class DanmakuController {
    private final DanmakuService danmakuService;

    public DanmakuController(DanmakuService danmakuService) {
        this.danmakuService = danmakuService;
    }

    @GetMapping
    public List<Map<String, Object>> list(
            @PathVariable Long videoId,
            @RequestParam(required = false) Double start,
            @RequestParam(required = false) Double end) {
        return danmakuService.list(videoId, start, end);
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> create(
            @PathVariable Long videoId,
            @CurrentUser User user,
            @Valid @RequestBody DanmakuRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(danmakuService.create(user, videoId, request));
    }

    @DeleteMapping("/{danmakuId}")
    public ResponseEntity<Void> delete(
            @PathVariable Long videoId,
            @PathVariable Long danmakuId,
            @CurrentUser User user) {
        danmakuService.delete(user, videoId, danmakuId);
        return ResponseEntity.noContent().build();
    }
}
