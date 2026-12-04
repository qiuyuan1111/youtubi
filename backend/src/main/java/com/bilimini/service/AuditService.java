package com.bilimini.service;

import com.bilimini.dto.PageResponse;
import com.bilimini.entity.AuditLog;
import com.bilimini.entity.User;
import com.bilimini.repository.AuditLogRepository;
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
public class AuditService {
    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final AuditLogRepository auditLogRepository;

    public AuditService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    /**
     * 审计写入使用独立事务，日志失败不影响管理操作本身。
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(User actor, String action, String targetType, Long targetId, String detail) {
        if (actor == null) {
            return;
        }
        try {
            AuditLog entry = new AuditLog();
            entry.setActorId(actor.getId());
            entry.setActorName(actor.getNickname());
            entry.setAction(action);
            entry.setTargetType(targetType);
            entry.setTargetId(targetId);
            entry.setDetail(detail == null ? "" : detail.substring(0, Math.min(500, detail.length())));
            auditLogRepository.save(entry);
        } catch (RuntimeException exception) {
            log.warn("写入审计日志失败: action={}, target={}:{}", action, targetType, targetId, exception);
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> list(int page, int size) {
        PageRequest pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(size, 1), 50),
                Sort.by(Sort.Direction.DESC, "id"));
        Page<AuditLog> result = auditLogRepository.findAll(pageable);
        return PageResponse.of(result.map(this::view));
    }

    private Map<String, Object> view(AuditLog entry) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", entry.getId());
        result.put("actorId", entry.getActorId());
        result.put("actorName", entry.getActorName());
        result.put("action", entry.getAction());
        result.put("targetType", entry.getTargetType());
        result.put("targetId", entry.getTargetId());
        result.put("detail", entry.getDetail());
        result.put("createTime", entry.getCreateTime());
        return result;
    }
}
