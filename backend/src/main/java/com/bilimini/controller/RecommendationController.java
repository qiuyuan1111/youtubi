package com.bilimini.controller;

import com.bilimini.config.CurrentUser;
import com.bilimini.dto.PageResponse;
import com.bilimini.entity.User;
import com.bilimini.service.RecommendationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api")
public class RecommendationController {
    private final RecommendationService recommendationService;

    public RecommendationController(RecommendationService recommendationService) {
        this.recommendationService = recommendationService;
    }

    @GetMapping("/recommendations")
    public PageResponse<Map<String, Object>> recommendations(
            @CurrentUser(required = false) User viewer,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size) {
        return recommendationService.recommend(Optional.ofNullable(viewer), page, size);
    }
}
