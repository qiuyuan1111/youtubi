package com.bilimini.service;

import com.bilimini.config.NotFoundException;
import com.bilimini.entity.User;
import com.bilimini.entity.Video;
import com.bilimini.repository.VideoRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class MediaService {
    private final MediaProcessingWorker worker;
    private final MediaTaskWriter taskWriter;
    private final VideoRepository videoRepository;
    private final AuditService auditService;
    private final boolean enabled;

    public MediaService(MediaProcessingWorker worker,
                        MediaTaskWriter taskWriter,
                        VideoRepository videoRepository,
                        AuditService auditService,
                        @Value("${app.media.enabled:true}") boolean enabled) {
        this.worker = worker;
        this.taskWriter = taskWriter;
        this.videoRepository = videoRepository;
        this.auditService = auditService;
        this.enabled = enabled;
    }

    public boolean enabled() {
        return enabled;
    }

    public void schedule(Long videoId) {
        if (enabled) {
            worker.processAsync(videoId);
        }
    }

    public void retry(User admin, Long videoId) {
        Video video = videoRepository.findById(videoId)
                .orElseThrow(() -> new NotFoundException("视频不存在"));
        if (video.getMediaStatus() == null || video.getMediaStatus() != 3) {
            throw new IllegalArgumentException("仅处理失败的视频可以重试");
        }
        if (!enabled) {
            throw new IllegalArgumentException("媒体处理未启用");
        }
        taskWriter.resetForRetry(videoId);
        auditService.record(admin, "MEDIA_RETRY", "VIDEO", videoId, "重新触发媒体处理");
        schedule(videoId);
    }
}
