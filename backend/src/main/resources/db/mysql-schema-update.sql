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
