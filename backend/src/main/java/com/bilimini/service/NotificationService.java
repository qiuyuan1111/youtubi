package com.bilimini.service;

import com.bilimini.config.NotFoundException;
import com.bilimini.dto.PageResponse;
import com.bilimini.entity.Notification;
import com.bilimini.entity.User;
import com.bilimini.repository.NotificationRepository;
import com.bilimini.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class NotificationService {
    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;

    public NotificationService(
            NotificationRepository notificationRepository,
            UserRepository userRepository) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
    }

    /**
     * 独立事务创建通知：主业务（评论、关注、审核）失败或通知本身失败都不互相回滚。
     * 调用方需要捕获异常，保证通知创建失败不影响主业务。
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void create(Long receiverId, Long actorId, String type, String targetType, Long targetId, String content) {
        if (receiverId == null || receiverId.equals(actorId)) {
            return;
        }
        User receiver = userRepository.findById(receiverId).orElse(null);
        if (receiver == null || receiver.getStatus() != 1) {
            return;
        }
        Notification notification = new Notification();
        notification.setReceiver(receiver);
        if (actorId != null) {
            notification.setActor(userRepository.getReferenceById(actorId));
        }
        notification.setType(type);
        notification.setTargetType(targetType);
        notification.setTargetId(targetId);
        notification.setContent(content == null ? "" : content.substring(0, Math.min(200, content.length())));
        notificationRepository.save(notification);
        log.info("创建站内通知: receiver={}, actor={}, type={}, target={}",
                receiverId, actorId, type, targetType);
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> list(User receiver, int page, int size) {
        PageRequest pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(size, 1), 30),
                Sort.by(Sort.Direction.DESC, "createTime"));
        Page<Notification> result = notificationRepository.findByReceiverId(receiver.getId(), pageable);
        return PageResponse.of(result.map(this::view));
    }

    @Transactional(readOnly = true)
    public long unreadCount(User receiver) {
        return notificationRepository.countByReceiverIdAndIsRead(receiver.getId(), false);
    }

    @Transactional
    public void markRead(User receiver, Long id) {
        Notification notification = notificationRepository.findByIdAndReceiverId(id, receiver.getId())
                .orElseThrow(() -> new NotFoundException("通知不存在"));
        if (!Boolean.TRUE.equals(notification.getIsRead())) {
            notification.setIsRead(true);
            notificationRepository.save(notification);
        }
    }

    @Transactional
    public void markAllRead(User receiver) {
        notificationRepository.markAllRead(receiver.getId());
    }

    private Map<String, Object> view(Notification notification) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", notification.getId());
        result.put("type", notification.getType());
        result.put("actorId", notification.getActor() == null ? null : notification.getActor().getId());
        result.put("actorNickname", notification.getActor() == null ? null : notification.getActor().getNickname());
        result.put("actorAvatar", notification.getActor() == null ? null : notification.getActor().getAvatar());
        result.put("targetType", notification.getTargetType());
        result.put("targetId", notification.getTargetId());
        result.put("content", notification.getContent());
        result.put("isRead", notification.getIsRead());
        result.put("createTime", notification.getCreateTime());
        return result;
    }
}
