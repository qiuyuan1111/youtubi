package com.bilimini.service;

import com.bilimini.entity.Video;
import com.bilimini.repository.VideoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MediaTaskWriter {
    private static final Logger log = LoggerFactory.getLogger(MediaTaskWriter.class);

    private final VideoRepository videoRepository;

    public MediaTaskWriter(VideoRepository videoRepository) {
        this.videoRepository = videoRepository;
    }

    @Transactional
    public void markProcessing(Long videoId) {
        videoRepository.findById(videoId).ifPresent(video -> {
            if (video.getMediaStatus() != null && video.getMediaStatus() == 2) {
                return;
            }
            video.setMediaStatus(1);
            video.setMediaError(null);
            videoRepository.save(video);
        });
    }

    @Transactional
    public void markReady(Long videoId, String playUrl, String coverUrl, Integer duration) {
        videoRepository.findById(videoId).ifPresent(video -> {
            video.setPlayUrl(playUrl);
            video.setVideoUrl(playUrl);
            if (coverUrl != null) {
                video.setCoverUrl(coverUrl);
            }
            if (duration != null && duration > 0) {
                video.setDuration(duration);
            }
            video.setMediaStatus(2);
            video.setMediaError(null);
            videoRepository.save(video);
        });
    }

    @Transactional
    public void markFailed(Long videoId, String error, String fallbackUrl) {
        videoRepository.findById(videoId).ifPresent(video -> {
            if (fallbackUrl != null) {
                video.setPlayUrl(fallbackUrl);
                video.setVideoUrl(fallbackUrl);
            }
            video.setMediaStatus(3);
            video.setMediaError(error == null ? "媒体处理失败" : error);
            videoRepository.save(video);
            log.warn("视频 {} 媒体处理失败: {}", videoId, error);
        });
    }

    @Transactional
    public void resetForRetry(Long videoId) {
        videoRepository.findById(videoId).ifPresent(video -> {
            video.setMediaStatus(0);
            video.setMediaError(null);
            videoRepository.save(video);
        });
    }

    @Transactional
    public void backfillLegacyVideos() {
        for (Video video : videoRepository.findMissingPlayUrl()) {
            video.setSourceUrl(video.getVideoUrl());
            video.setPlayUrl(video.getVideoUrl());
            video.setMediaStatus(2);
            videoRepository.save(video);
        }
    }
}