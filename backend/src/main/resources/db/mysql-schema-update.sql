-- 存量 MySQL 数据卷的幂等增量迁移，每次启动执行。
-- 新建数据卷由 database/bili_mini.sql 直接建出完整结构，这里会跳过。

SET @token_version_exists = (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'sys_user'
      AND COLUMN_NAME = 'token_version'
);

SET @ddl = IF(@token_version_exists = 0,
    'ALTER TABLE sys_user ADD COLUMN token_version INT NOT NULL DEFAULT 0',
    'DO 0');

PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 两级回复保留直接回复对象，用于正确显示 @用户并发送通知。
SET @reply_to_user_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'video_comment'
      AND COLUMN_NAME = 'reply_to_user_id'
);
SET @ddl = IF(@reply_to_user_exists = 0,
    'ALTER TABLE video_comment ADD COLUMN reply_to_user_id BIGINT DEFAULT NULL',
    'DO 0');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @reply_to_user_index_exists = (
    SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'video_comment'
      AND INDEX_NAME = 'idx_comment_reply_to_user'
);
SET @ddl = IF(@reply_to_user_index_exists = 0,
    'ALTER TABLE video_comment ADD KEY idx_comment_reply_to_user (reply_to_user_id)',
    'DO 0');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @reply_to_user_fk_exists = (
    SELECT COUNT(*) FROM information_schema.TABLE_CONSTRAINTS
    WHERE CONSTRAINT_SCHEMA = DATABASE()
      AND TABLE_NAME = 'video_comment'
      AND CONSTRAINT_NAME = 'fk_comment_reply_to_user'
);
SET @ddl = IF(@reply_to_user_fk_exists = 0,
    'ALTER TABLE video_comment ADD CONSTRAINT fk_comment_reply_to_user FOREIGN KEY (reply_to_user_id) REFERENCES sys_user(id) ON DELETE SET NULL',
    'DO 0');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 记录回复的直接目标评论，用于隐藏/恢复时沿回复链级联。
SET @reply_to_comment_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'video_comment'
      AND COLUMN_NAME = 'reply_to_comment_id'
);
SET @ddl = IF(@reply_to_comment_exists = 0,
    'ALTER TABLE video_comment ADD COLUMN reply_to_comment_id BIGINT DEFAULT NULL',
    'DO 0');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @reply_to_comment_index_exists = (
    SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'video_comment'
      AND INDEX_NAME = 'idx_comment_reply_to_comment'
);
SET @ddl = IF(@reply_to_comment_index_exists = 0,
    'ALTER TABLE video_comment ADD KEY idx_comment_reply_to_comment (reply_to_comment_id)',
    'DO 0');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @reply_to_comment_fk_exists = (
    SELECT COUNT(*) FROM information_schema.TABLE_CONSTRAINTS
    WHERE CONSTRAINT_SCHEMA = DATABASE()
      AND TABLE_NAME = 'video_comment'
      AND CONSTRAINT_NAME = 'fk_comment_reply_to_comment'
);
SET @ddl = IF(@reply_to_comment_fk_exists = 0,
    'ALTER TABLE video_comment ADD CONSTRAINT fk_comment_reply_to_comment FOREIGN KEY (reply_to_comment_id) REFERENCES video_comment(id) ON DELETE SET NULL',
    'DO 0');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 第二版社区功能：关注关系、站内通知、视频标签。
CREATE TABLE IF NOT EXISTS user_follow (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    follower_id BIGINT NOT NULL COMMENT '关注者用户ID',
    followed_id BIGINT NOT NULL COMMENT '被关注用户ID',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_follow_follower FOREIGN KEY (follower_id) REFERENCES sys_user(id) ON DELETE CASCADE,
    CONSTRAINT fk_follow_followed FOREIGN KEY (followed_id) REFERENCES sys_user(id) ON DELETE CASCADE,
    UNIQUE KEY uk_follow_follower_followed (follower_id, followed_id),
    KEY idx_follow_followed (followed_id)
) ENGINE=InnoDB COMMENT='用户关注关系表';

CREATE TABLE IF NOT EXISTS notification (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    receiver_id BIGINT NOT NULL COMMENT '接收用户ID',
    actor_id BIGINT DEFAULT NULL COMMENT '触发用户ID',
    type VARCHAR(30) NOT NULL COMMENT 'FOLLOW、COMMENT、REPLY或REVIEW',
    target_type VARCHAR(30) NOT NULL COMMENT 'VIDEO或USER',
    target_id BIGINT NOT NULL COMMENT '目标对象ID',
    content VARCHAR(255) NOT NULL COMMENT '通知摘要',
    is_read TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否已读',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_notification_receiver FOREIGN KEY (receiver_id) REFERENCES sys_user(id) ON DELETE CASCADE,
    KEY idx_notification_receiver_read_time (receiver_id, is_read, create_time)
) ENGINE=InnoDB COMMENT='站内通知表';

CREATE TABLE IF NOT EXISTS video_tag (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    name VARCHAR(50) NOT NULL COMMENT '标签名称',
    status INT NOT NULL DEFAULT 1 COMMENT '0禁用，1启用',
    use_count INT NOT NULL DEFAULT 0 COMMENT '使用该标签的视频数量',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_tag_name (name)
) ENGINE=InnoDB COMMENT='视频标签表';

CREATE TABLE IF NOT EXISTS video_tag_relation (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    video_id BIGINT NOT NULL COMMENT '视频ID',
    tag_id BIGINT NOT NULL COMMENT '标签ID',
    CONSTRAINT fk_tag_relation_video FOREIGN KEY (video_id) REFERENCES video(id) ON DELETE CASCADE,
    CONSTRAINT fk_tag_relation_tag FOREIGN KEY (tag_id) REFERENCES video_tag(id) ON DELETE CASCADE,
    UNIQUE KEY uk_tag_relation_video_tag (video_id, tag_id)
) ENGINE=InnoDB COMMENT='视频与标签关联表';

INSERT IGNORE INTO video_tag (name, status, use_count) VALUES
('教程', 1, 0), ('搞笑', 1, 0), ('原创', 1, 0), ('翻唱', 1, 0),
('实况', 1, 0), ('攻略', 1, 0), ('评测', 1, 0), ('日常', 1, 0),
('Vlog', 1, 0), ('知识分享', 1, 0), ('动漫', 1, 0), ('短片', 1, 0);

-- 第三版：媒体处理字段、弹幕与审计日志。
SET @source_url_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'video' AND COLUMN_NAME = 'source_url'
);
SET @ddl = IF(@source_url_exists = 0,
    'ALTER TABLE video ADD COLUMN source_url VARCHAR(255) DEFAULT NULL COMMENT ''原始上传文件地址'' AFTER video_url',
    'DO 0');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @play_url_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'video' AND COLUMN_NAME = 'play_url'
);
SET @ddl = IF(@play_url_exists = 0,
    'ALTER TABLE video ADD COLUMN play_url VARCHAR(255) DEFAULT NULL COMMENT ''转码后的播放地址'' AFTER source_url',
    'DO 0');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @media_status_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'video' AND COLUMN_NAME = 'media_status'
);
SET @ddl = IF(@media_status_exists = 0,
    'ALTER TABLE video ADD COLUMN media_status INT NOT NULL DEFAULT 0 COMMENT ''0待处理，1处理中，2已就绪，3处理失败'' AFTER play_url',
    'DO 0');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @media_error_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'video' AND COLUMN_NAME = 'media_error'
);
SET @ddl = IF(@media_error_exists = 0,
    'ALTER TABLE video ADD COLUMN media_error VARCHAR(500) DEFAULT NULL COMMENT ''媒体处理失败原因'' AFTER media_status',
    'DO 0');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

CREATE TABLE IF NOT EXISTS video_danmaku (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '弹幕ID',
    video_id BIGINT NOT NULL COMMENT '视频ID',
    user_id BIGINT NOT NULL COMMENT '发送用户ID',
    content VARCHAR(100) NOT NULL COMMENT '弹幕内容',
    time_seconds DOUBLE NOT NULL DEFAULT 0 COMMENT '弹幕出现时间，单位为秒',
    color INT NOT NULL DEFAULT 16777215 COMMENT '弹幕颜色（RGB整数）',
    status INT NOT NULL DEFAULT 1 COMMENT '0隐藏，1正常',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_danmaku_video FOREIGN KEY (video_id) REFERENCES video(id) ON DELETE CASCADE,
    CONSTRAINT fk_danmaku_user FOREIGN KEY (user_id) REFERENCES sys_user(id) ON DELETE CASCADE,
    KEY idx_danmaku_video_time (video_id, status, time_seconds),
    KEY idx_danmaku_user_time (user_id, create_time)
) ENGINE=InnoDB COMMENT='视频弹幕表';

CREATE TABLE IF NOT EXISTS audit_log (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '审计ID',
    actor_id BIGINT NOT NULL COMMENT '操作管理员ID',
    actor_name VARCHAR(50) NOT NULL COMMENT '操作人昵称快照',
    action VARCHAR(50) NOT NULL COMMENT '操作类型',
    target_type VARCHAR(30) NOT NULL COMMENT '目标类型',
    target_id BIGINT DEFAULT NULL COMMENT '目标ID',
    detail VARCHAR(500) DEFAULT NULL COMMENT '操作详情',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_audit_actor_time (actor_id, create_time),
    KEY idx_audit_target (target_type, target_id)
) ENGINE=InnoDB COMMENT='管理操作审计日志表';

-- 存量视频直接使用原地址播放，避免媒体处理开关变化后无法播放。
UPDATE video
SET source_url = video_url, play_url = video_url, media_status = 2
WHERE source_url IS NULL;
