package com.bilimini.service;

import com.bilimini.repository.VideoRepository;
import com.bilimini.entity.Video;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

@Service
public class MediaProcessingWorker {
    private static final Logger log = LoggerFactory.getLogger(MediaProcessingWorker.class);

    private final MediaTaskWriter taskWriter;
    private final VideoRepository videoRepository;
    private final StorageService storageService;
    private final MeterRegistry meterRegistry;
    private final boolean enabled;
    private final String ffmpeg;
    private final String ffprobe;

    public MediaProcessingWorker(
            MediaTaskWriter taskWriter,
            VideoRepository videoRepository,
            StorageService storageService,
            MeterRegistry meterRegistry,
            @Value("${app.media.enabled:true}") boolean enabled,
            @Value("${app.media.ffmpeg:ffmpeg}") String ffmpeg,
            @Value("${app.media.ffprobe:ffprobe}") String ffprobe) {
        this.taskWriter = taskWriter;
        this.videoRepository = videoRepository;
        this.storageService = storageService;
        this.meterRegistry = meterRegistry;
        this.enabled = enabled;
        this.ffmpeg = ffmpeg;
        this.ffprobe = ffprobe;
    }

    @Async("mediaTaskExecutor")
    public void processAsync(Long videoId) {
        if (!enabled) {
            return;
        }
        Video video = videoRepository.findById(videoId).orElse(null);
        if (video == null || video.getMediaStatus() != null && video.getMediaStatus() == 2) {
            return;
        }
        String sourceUrl = video.getSourceUrl() != null ? video.getSourceUrl() : video.getVideoUrl();
        Path source = storageService.resolve(sourceUrl);
        if (source == null || !Files.exists(source)) {
            fail(videoId, "源视频文件不存在", sourceUrl);
            return;
        }
        if (!commandAvailable(ffmpeg)) {
            fail(videoId, "未检测到 FFmpeg，已直接使用原始视频", sourceUrl);
            return;
        }

        taskWriter.markProcessing(videoId);
        String lastError = "转码失败";
        for (int attempt = 1; attempt <= 2; attempt++) {
            try {
                Path output = storageService.allocate("videos", "mp4");
                CommandResult command = run(10, TimeUnit.MINUTES,
                        ffmpeg, "-y", "-i", source.toString(),
                        "-c:v", "libx264", "-preset", "veryfast", "-crf", "23",
                        "-vf", "scale=-2:720",
                        "-c:a", "aac", "-b:a", "128k",
                        "-movflags", "+faststart",
                        output.toString());
                if (command.exitCode() != 0 || !Files.exists(output) || Files.size(output) == 0) {
                    Files.deleteIfExists(output);
                    lastError = "转码失败：" + command.summary();
                    throw new IOException(lastError);
                }

                String coverUrl = video.getCoverUrl();
                if (coverUrl == null || coverUrl.isBlank()) {
                    Path cover = storageService.allocate("covers", "jpg");
                    CommandResult coverResult = run(2, TimeUnit.MINUTES,
                            ffmpeg, "-y", "-ss", "0", "-i", source.toString(),
                            "-frames:v", "1", "-vf", "scale=640:-2", cover.toString());
                    if (coverResult.exitCode() == 0 && Files.exists(cover) && Files.size(cover) > 0) {
                        coverUrl = storageService.urlOf(cover);
                    } else {
                        Files.deleteIfExists(cover);
                    }
                }

                Integer duration = probeDuration(source);
                taskWriter.markReady(videoId, storageService.urlOf(output), coverUrl, duration);
                meterRegistry.counter("media.transcode.success").increment();
                log.info("视频 {} 转码完成", videoId);
                return;
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                lastError = "转码被中断";
                break;
            } catch (Exception exception) {
                lastError = "第" + attempt + "次转码失败：" + exception.getMessage();
                log.warn("视频 {} {}", videoId, lastError);
                try {
                    Thread.sleep(500);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        fail(videoId, lastError, sourceUrl);
    }

    @PreDestroy
    void shutdown() {
        // 进程由命令超时自行结束，无需额外清理
    }

    private void fail(Long videoId, String error, String fallbackUrl) {
        taskWriter.markFailed(videoId, error, fallbackUrl);
        meterRegistry.counter("media.transcode.failed").increment();
    }

    private Integer probeDuration(Path source) {
        CommandResult result;
        try {
            result = run(1, TimeUnit.MINUTES,
                    ffprobe, "-v", "error",
                    "-show_entries", "format=duration",
                    "-of", "default=noprint_wrappers=1:nokey=1",
                    source.toString());
        } catch (Exception exception) {
            return null;
        }
        if (result.exitCode() != 0) {
            return null;
        }
        try {
            double seconds = Double.parseDouble(result.output().trim());
            return (int) Math.round(seconds);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private boolean commandAvailable(String command) {
        try {
            CommandResult result = run(5, TimeUnit.SECONDS, command, "-version");
            return result.exitCode() == 0;
        } catch (Exception exception) {
            return false;
        }
    }

    private CommandResult run(long timeout, TimeUnit unit, String... command)
            throws IOException, InterruptedException {
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.redirectErrorStream(true);
        Process process = builder.start();
        StringBuilder output = new StringBuilder();
        AtomicReference<Throwable> readFailure = new AtomicReference<>();
        Thread reader = new Thread(() -> {
            try (InputStream input = process.getInputStream()) {
                byte[] buffer = new byte[4096];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    if (output.length() < 8192) {
                        output.append(new String(buffer, 0, read, StandardCharsets.UTF_8));
                    }
                }
            } catch (Throwable throwable) {
                readFailure.set(throwable);
            }
        });
        reader.setDaemon(true);
        reader.start();
        if (!process.waitFor(timeout, unit)) {
            process.destroyForcibly();
            process.waitFor(5, TimeUnit.SECONDS);
            throw new IOException("命令执行超时");
        }
        reader.join(2000);
        if (readFailure.get() != null) {
            throw new IOException("读取命令输出失败", readFailure.get());
        }
        return new CommandResult(process.exitValue(), output.toString());
    }

    private record CommandResult(int exitCode, String output) {
        String summary() {
            String text = output == null ? "" : output.trim();
            return text.length() > 300 ? text.substring(text.length() - 300) : text;
        }
    }
}
