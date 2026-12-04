package com.bilimini.service;

import com.bilimini.config.ForbiddenException;
import com.bilimini.config.NotFoundException;
import com.bilimini.config.TooManyRequestsException;
import com.bilimini.dto.DanmakuRequest;
import com.bilimini.dto.PageResponse;
import com.bilimini.entity.Danmaku;
import com.bilimini.entity.User;
import com.bilimini.entity.Video;
import com.bilimini.repository.DanmakuRepository;
import com.bilimini.repository.VideoRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class DanmakuService {
    private static final Set<Integer> ALLOWED_COLORS = Set.of(0xFFFFFF, 0xFB7299, 0x4C9BF5, 0x2ECC71, 0xFFD700, 0xFF8C00);
    private static final int MAX_PER_10_SECONDS = 5;
    private static final int MAX_PER_MINUTE = 20;
    private static final int MAX_WINDOW_ITEMS = 500;
    private static final double DEFAULT_WINDOW_SECONDS = 120;

    private final DanmakuRepository danmakuRepository;
    private final VideoRepository videoRepository;
    private final AuditService auditService;

    public DanmakuService(DanmakuRepository danmakuRepository,
                          VideoRepository videoRepository,
                          AuditService auditService) {
        this.danmakuRepository = danmakuRepository;
        this.videoRepository = videoRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> list(Long videoId, Double start, Double end) {
        requirePublishedVideo(videoId);
        double from = start == null ? 0 : Math.max(0, start);
        double to = end == null ? from + DEFAULT_WINDOW_SECONDS : end;
        if (to <= from) {
            throw new IllegalArgumentException("时间窗口不合法");
        }
        List<Danmaku> items = danmakuRepository.findVisibleInWindow(videoId, from, to);
        if (items.size() > MAX_WINDOW_ITEMS) {
            items = items.subList(0, MAX_WINDOW_ITEMS);
        }
        return items.stream().map(this::view).toList();
    }

    @Transactional
    public Map<String, Object> create(User user, Long videoId, DanmakuRequest request) {
        Video video = requirePublishedVideo(videoId);
        String content = request.content() == null ? "" : request.content().trim();
        if (content.isEmpty() || content.length() > 100) {
            throw new IllegalArgumentException("弹幕长度应为1至100个字符");
        }
        double time = request.time();
        double duration = video.getDuration() == null ? 0 : video.getDuration();
        if (time < 0 || (duration > 0 && time > duration + 3)) {
            throw new IllegalArgumentException("弹幕时间超出视频时长");
        }
        int color = request.color() == null ? 0xFFFFFF : request.color();
        if (!ALLOWED_COLORS.contains(color)) {
            throw new IllegalArgumentException("不支持该弹幕颜色");
        }
        LocalDateTime now = LocalDateTime.now();
        if (danmakuRepository.countByUserIdAndVideoIdAndCreateTimeAfter(user.getId(), videoId, now.minusSeconds(10))
                >= MAX_PER_10_SECONDS
                || danmakuRepository.countByUserIdAndVideoIdAndCreateTimeAfter(user.getId(), videoId, now.minusMinutes(1))
                >= MAX_PER_MINUTE) {
            throw new TooManyRequestsException("弹幕发送太频繁，请稍后再试");
        }
        Danmaku danmaku = new Danmaku();
        danmaku.setVideo(video);
        danmaku.setUser(user);
        danmaku.setContent(content);
        danmaku.setTimeSeconds(Math.round(time * 10) / 10.0);
        danmaku.setColor(color);
        danmaku.setStatus(1);
        return view(danmakuRepository.save(danmaku));
    }

    @Transactional
    public void delete(User user, Long videoId, Long danmakuId) {
        Danmaku danmaku = danmakuRepository.findByIdAndVideoId(danmakuId, videoId)
                .orElseThrow(() -> new NotFoundException("弹幕不存在"));
        boolean admin = "ADMIN".equals(user.getRole());
        if (!admin && !danmaku.getUser().getId().equals(user.getId())) {
            throw new ForbiddenException("无权删除该弹幕");
        }
        danmakuRepository.delete(danmaku);
        if (admin) {
            auditService.record(user, "DANMAKU_DELETE", "DANMAKU", danmakuId, danmaku.getContent());
        }
    }

    @Transactional
    public void changeStatus(User admin, Long id, int status) {
        if (status != 0 && status != 1) {
            throw new IllegalArgumentException("弹幕状态只能是0或1");
        }
        Danmaku danmaku = danmakuRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("弹幕不存在"));
        int previous = danmaku.getStatus();
        danmaku.setStatus(status);
        danmakuRepository.save(danmaku);
        if (previous != status) {
            auditService.record(admin, status == 0 ? "DANMAKU_HIDE" : "DANMAKU_RESTORE",
                    "DANMAKU", id, danmaku.getContent());
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> adminList(int page, int size) {
        PageRequest pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(size, 1), 50));
        return PageResponse.of(danmakuRepository.findForAdmin(pageable).map(danmaku -> {
            Map<String, Object> value = view(danmaku);
            value.put("videoId", danmaku.getVideo().getId());
            value.put("videoTitle", danmaku.getVideo().getTitle());
            value.put("status", danmaku.getStatus());
            return value;
        }));
    }

    private Video requirePublishedVideo(Long videoId) {
        Video video = videoRepository.findById(videoId)
                .orElseThrow(() -> new NotFoundException("视频不存在"));
        if (video.getStatus() != 1) {
            throw new NotFoundException("视频不存在");
        }
        return video;
    }

    private Map<String, Object> view(Danmaku danmaku) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", danmaku.getId());
        result.put("content", danmaku.getContent());
        result.put("time", danmaku.getTimeSeconds());
        result.put("color", String.format("#%06X", danmaku.getColor()));
        result.put("userId", danmaku.getUser().getId());
        result.put("nickname", danmaku.getUser().getNickname());
        result.put("avatar", danmaku.getUser().getAvatar());
        result.put("createTime", danmaku.getCreateTime());
        return result;
    }
}
