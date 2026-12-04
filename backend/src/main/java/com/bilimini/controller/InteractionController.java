package com.bilimini.controller;

import com.bilimini.config.CurrentUser;
import com.bilimini.dto.CommentRequest;
import com.bilimini.dto.PageResponse;
import com.bilimini.entity.User;
import com.bilimini.service.InteractionService;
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

import java.util.Map;

@RestController
@RequestMapping("/api/videos/{videoId}")
public class InteractionController {
    private final InteractionService interactionService;

    public InteractionController(InteractionService interactionService) {
        this.interactionService = interactionService;
    }

    @PostMapping("/like")
    public Map<String, Object> toggleLike(
            @PathVariable Long videoId,
            @CurrentUser User user) {
        return interactionService.toggleLike(user, videoId);
    }

    @PostMapping("/favorite")
    public Map<String, Object> toggleFavorite(
            @PathVariable Long videoId,
            @CurrentUser User user) {
        return interactionService.toggleFavorite(user, videoId);
    }

    @GetMapping("/comments")
    public PageResponse<Map<String, Object>> comments(
            @PathVariable Long videoId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @CurrentUser(required = false) User viewer) {
        return interactionService.comments(videoId, page, size, viewer);
    }

    @GetMapping("/comments/{commentId}/replies")
    public PageResponse<Map<String, Object>> replies(
            @PathVariable Long videoId,
            @PathVariable Long commentId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @CurrentUser(required = false) User viewer) {
        return interactionService.replies(videoId, commentId, page, size, viewer);
    }

    @PostMapping("/comments")
    public ResponseEntity<Map<String, Object>> addComment(
            @PathVariable Long videoId,
            @CurrentUser User user,
            @Valid @RequestBody CommentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(interactionService.addComment(user, videoId, request));
    }

    @DeleteMapping("/comments/{commentId}")
    public ResponseEntity<Void> deleteComment(
            @PathVariable Long videoId,
            @PathVariable Long commentId,
            @CurrentUser User user) {
        interactionService.deleteComment(user, videoId, commentId);
        return ResponseEntity.noContent().build();
    }
}
