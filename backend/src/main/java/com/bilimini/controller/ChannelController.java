package com.bilimini.controller;

import com.bilimini.config.CurrentUser;
import com.bilimini.dto.PageResponse;
import com.bilimini.entity.User;
import com.bilimini.service.ChannelService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api")
public class ChannelController {
    private final ChannelService channelService;

    public ChannelController(ChannelService channelService) {
        this.channelService = channelService;
    }

    @GetMapping("/users/{id}")
    public Map<String, Object> profile(
            @PathVariable Long id,
            @CurrentUser(required = false) User viewer) {
        return channelService.profile(id, Optional.ofNullable(viewer));
    }

    @GetMapping("/users/{id}/videos")
    public PageResponse<Map<String, Object>> videos(
            @PathVariable Long id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size) {
        return channelService.videos(id, page, size);
    }

    @PostMapping("/users/{id}/follow")
    public Map<String, Object> toggleFollow(
            @PathVariable Long id,
            @CurrentUser User user) {
        return channelService.toggleFollow(user, id);
    }

    @GetMapping("/users/me/following")
    public PageResponse<Map<String, Object>> following(
            @CurrentUser User user,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return channelService.following(user, page, size);
    }

    @GetMapping("/users/me/followers")
    public PageResponse<Map<String, Object>> followers(
            @CurrentUser User user,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return channelService.followers(user, page, size);
    }

    @GetMapping("/feed/following")
    public PageResponse<Map<String, Object>> feed(
            @CurrentUser User user,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size) {
        return channelService.feed(user, page, size);
    }
}
