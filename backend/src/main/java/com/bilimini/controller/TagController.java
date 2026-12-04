package com.bilimini.controller;

import com.bilimini.service.VideoService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class TagController {
    private final VideoService videoService;

    public TagController(VideoService videoService) {
        this.videoService = videoService;
    }

    @GetMapping("/tags")
    public List<Map<String, Object>> tags() {
        return videoService.tags();
    }
}
