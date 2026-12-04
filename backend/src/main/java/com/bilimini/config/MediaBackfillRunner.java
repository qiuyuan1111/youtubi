package com.bilimini.config;

import com.bilimini.service.MediaTaskWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class MediaBackfillRunner implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(MediaBackfillRunner.class);

    private final MediaTaskWriter taskWriter;

    public MediaBackfillRunner(MediaTaskWriter taskWriter) {
        this.taskWriter = taskWriter;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            taskWriter.backfillLegacyVideos();
        } catch (RuntimeException exception) {
            log.warn("旧视频媒体字段回填失败", exception);
        }
    }
}
