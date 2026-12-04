package com.bilimini.service;

import com.bilimini.entity.WatchHistory;
import com.bilimini.repository.UserRepository;
import com.bilimini.repository.VideoRepository;
import com.bilimini.repository.WatchHistoryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HistoryWriter {
    private final WatchHistoryRepository historyRepository;
    private final UserRepository userRepository;
    private final VideoRepository videoRepository;

    public HistoryWriter(
            WatchHistoryRepository historyRepository,
            UserRepository userRepository,
            VideoRepository videoRepository) {
        this.historyRepository = historyRepository;
        this.userRepository = userRepository;
        this.videoRepository = videoRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void createIfAbsent(Long userId, Long videoId) {
        if (historyRepository.findByUserIdAndVideoId(userId, videoId).isPresent()) {
            return;
        }
        WatchHistory history = new WatchHistory();
        history.setUser(userRepository.getReferenceById(userId));
        history.setVideo(videoRepository.getReferenceById(videoId));
        history.setProgress(0);
        historyRepository.saveAndFlush(history);
    }
}
