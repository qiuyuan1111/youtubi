SET NAMES utf8mb4;

CREATE DATABASE IF NOT EXISTS bili_mini
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_unicode_ci;

USE bili_mini;

CREATE TABLE sys_user (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '用户ID',
    username VARCHAR(50) NOT NULL COMMENT '登录账号',
    password VARCHAR(100) NOT NULL COMMENT '加密密码',
    nickname VARCHAR(50) NOT NULL COMMENT '用户昵称',
    avatar VARCHAR(255) DEFAULT NULL COMMENT '头像地址',
    introduction VARCHAR(255) DEFAULT NULL COMMENT '个人简介',
    role VARCHAR(20) NOT NULL DEFAULT 'USER' COMMENT 'USER或ADMIN',
    status INT NOT NULL DEFAULT 1 COMMENT '0禁用，1正常',
    token_version INT NOT NULL DEFAULT 0 COMMENT '令牌版本，修改密码后递增使旧令牌失效',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_username (username),
    KEY idx_nickname (nickname)
) ENGINE=InnoDB COMMENT='用户表';

CREATE TABLE video_category (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '分类ID',
    name VARCHAR(50) NOT NULL COMMENT '分类名称',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '显示顺序',
    status INT NOT NULL DEFAULT 1 COMMENT '0禁用，1启用',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_category_name (name)
) ENGINE=InnoDB COMMENT='视频分类表';

CREATE TABLE video (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '视频ID',
    user_id BIGINT NOT NULL COMMENT '投稿用户ID',
    category_id BIGINT NOT NULL COMMENT '视频分类ID',
    title VARCHAR(100) NOT NULL COMMENT '视频标题',
    description TEXT DEFAULT NULL COMMENT '视频简介',
    video_url VARCHAR(255) NOT NULL COMMENT '当前播放地址',
    source_url VARCHAR(255) DEFAULT NULL COMMENT '原始上传文件地址',
    play_url VARCHAR(255) DEFAULT NULL COMMENT '转码后的播放地址',
    media_status INT NOT NULL DEFAULT 0 COMMENT '0待处理，1处理中，2已就绪，3处理失败',
    media_error VARCHAR(500) DEFAULT NULL COMMENT '媒体处理失败原因',
    cover_url VARCHAR(255) DEFAULT NULL COMMENT '封面地址',
    duration INT NOT NULL DEFAULT 0 COMMENT '视频时长，单位为秒',
    view_count BIGINT NOT NULL DEFAULT 0 COMMENT '播放次数',
    like_count BIGINT NOT NULL DEFAULT 0 COMMENT '点赞次数',
    favorite_count BIGINT NOT NULL DEFAULT 0 COMMENT '收藏次数',
    comment_count BIGINT NOT NULL DEFAULT 0 COMMENT '评论数量',
    status INT NOT NULL DEFAULT 1 COMMENT '0待审核，1已发布，2已下架',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_video_user FOREIGN KEY (user_id) REFERENCES sys_user(id) ON DELETE CASCADE,
    CONSTRAINT fk_video_category FOREIGN KEY (category_id) REFERENCES video_category(id) ON DELETE RESTRICT,
    KEY idx_video_user (user_id),
    KEY idx_video_category (category_id),
    KEY idx_video_status_time (status, create_time),
    KEY idx_video_title (title)
) ENGINE=InnoDB COMMENT='视频信息表';

CREATE TABLE video_comment (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '评论ID',
    video_id BIGINT NOT NULL COMMENT '视频ID',
    user_id BIGINT NOT NULL COMMENT '评论用户ID',
    parent_id BIGINT DEFAULT NULL COMMENT '父评论ID，一级评论为空',
    reply_to_user_id BIGINT DEFAULT NULL COMMENT '直接回复的用户ID',
    reply_to_comment_id BIGINT DEFAULT NULL COMMENT '直接回复的评论ID',
    content VARCHAR(500) NOT NULL COMMENT '评论内容',
    status INT NOT NULL DEFAULT 1 COMMENT '0删除，1正常',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_comment_video FOREIGN KEY (video_id) REFERENCES video(id) ON DELETE CASCADE,
    CONSTRAINT fk_comment_user FOREIGN KEY (user_id) REFERENCES sys_user(id) ON DELETE CASCADE,
    CONSTRAINT fk_comment_parent FOREIGN KEY (parent_id) REFERENCES video_comment(id) ON DELETE CASCADE,
    CONSTRAINT fk_comment_reply_to_user FOREIGN KEY (reply_to_user_id) REFERENCES sys_user(id) ON DELETE SET NULL,
    CONSTRAINT fk_comment_reply_to_comment FOREIGN KEY (reply_to_comment_id) REFERENCES video_comment(id) ON DELETE SET NULL,
    KEY idx_comment_video_time (video_id, create_time),
    KEY idx_comment_user (user_id),
    KEY idx_comment_parent (parent_id),
    KEY idx_comment_reply_to_user (reply_to_user_id),
    KEY idx_comment_reply_to_comment (reply_to_comment_id)
) ENGINE=InnoDB COMMENT='视频评论表';

CREATE TABLE video_danmaku (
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

CREATE TABLE audit_log (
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

CREATE TABLE video_like (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    video_id BIGINT NOT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_like_user FOREIGN KEY (user_id) REFERENCES sys_user(id) ON DELETE CASCADE,
    CONSTRAINT fk_like_video FOREIGN KEY (video_id) REFERENCES video(id) ON DELETE CASCADE,
    UNIQUE KEY uk_like_user_video (user_id, video_id),
    KEY idx_like_video (video_id)
) ENGINE=InnoDB COMMENT='视频点赞记录表';

CREATE TABLE video_favorite (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    video_id BIGINT NOT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_favorite_user FOREIGN KEY (user_id) REFERENCES sys_user(id) ON DELETE CASCADE,
    CONSTRAINT fk_favorite_video FOREIGN KEY (video_id) REFERENCES video(id) ON DELETE CASCADE,
    UNIQUE KEY uk_favorite_user_video (user_id, video_id),
    KEY idx_favorite_video (video_id)
) ENGINE=InnoDB COMMENT='视频收藏记录表';

CREATE TABLE watch_history (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    video_id BIGINT NOT NULL,
    progress INT NOT NULL DEFAULT 0 COMMENT '播放进度，单位为秒',
    watch_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_history_user FOREIGN KEY (user_id) REFERENCES sys_user(id) ON DELETE CASCADE,
    CONSTRAINT fk_history_video FOREIGN KEY (video_id) REFERENCES video(id) ON DELETE CASCADE,
    UNIQUE KEY uk_history_user_video (user_id, video_id),
    KEY idx_history_user_time (user_id, watch_time)
) ENGINE=InnoDB COMMENT='观看历史表';

CREATE TABLE user_follow (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '关注关系ID',
    follower_id BIGINT NOT NULL COMMENT '关注者用户ID',
    followed_id BIGINT NOT NULL COMMENT '被关注用户ID',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_follow_follower FOREIGN KEY (follower_id) REFERENCES sys_user(id) ON DELETE CASCADE,
    CONSTRAINT fk_follow_followed FOREIGN KEY (followed_id) REFERENCES sys_user(id) ON DELETE CASCADE,
    UNIQUE KEY uk_follow_follower_followed (follower_id, followed_id),
    KEY idx_follow_followed (followed_id)
) ENGINE=InnoDB COMMENT='用户关注关系表';

CREATE TABLE notification (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '通知ID',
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

CREATE TABLE video_tag (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '标签ID',
    name VARCHAR(50) NOT NULL COMMENT '标签名称',
    status INT NOT NULL DEFAULT 1 COMMENT '0禁用，1启用',
    use_count INT NOT NULL DEFAULT 0 COMMENT '使用该标签的视频数量',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_tag_name (name)
) ENGINE=InnoDB COMMENT='视频标签表';

CREATE TABLE video_tag_relation (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '关联ID',
    video_id BIGINT NOT NULL COMMENT '视频ID',
    tag_id BIGINT NOT NULL COMMENT '标签ID',
    CONSTRAINT fk_tag_relation_video FOREIGN KEY (video_id) REFERENCES video(id) ON DELETE CASCADE,
    CONSTRAINT fk_tag_relation_tag FOREIGN KEY (tag_id) REFERENCES video_tag(id) ON DELETE CASCADE,
    UNIQUE KEY uk_tag_relation_video_tag (video_id, tag_id)
) ENGINE=InnoDB COMMENT='视频与标签关联表';

INSERT INTO video_category (name, sort_order) VALUES
('动画', 1), ('游戏', 2), ('音乐', 3), ('知识', 4),
('科技', 5), ('生活', 6), ('影视', 7);

INSERT INTO video_tag (name, status, use_count) VALUES
('教程', 1, 0), ('搞笑', 1, 0), ('原创', 1, 0), ('翻唱', 1, 0),
('实况', 1, 0), ('攻略', 1, 0), ('评测', 1, 0), ('日常', 1, 0),
('Vlog', 1, 0), ('知识分享', 1, 0), ('动漫', 1, 0), ('短片', 1, 0);

