package com.bilimini;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * MySQL 使用 ddl-auto=validate，新增字段必须同时出现在全量初始化脚本与幂等升级脚本中。
 * 该测试防止两处脚本漂移，无需 Docker 即可执行。
 */
class SchemaMigrationTests {
    private static final List<String> REQUIRED_COLUMNS = List.of(
            "token_version", "source_url", "play_url", "media_status", "media_error");
    private static final List<String> REQUIRED_TABLES = List.of("video_danmaku", "audit_log");

    @Test
    void freshSchemaAndUpgradeScriptStayInSync() throws Exception {
        String fresh = read("..", "database", "bili_mini.sql").toLowerCase();
        String upgrade = read("src", "main", "resources", "db", "mysql-schema-update.sql").toLowerCase();

        for (String column : REQUIRED_COLUMNS) {
            assertThat(fresh).as("初始化脚本缺少字段 %s", column).contains(column);
            assertThat(upgrade).as("升级脚本缺少字段 %s", column).contains(column);
        }
        for (String table : REQUIRED_TABLES) {
            assertThat(fresh).as("初始化脚本缺少表 %s", table).contains("create table " + table);
            assertThat(upgrade).as("升级脚本缺少表 %s", table).contains("create table if not exists " + table);
        }
        assertThat(upgrade)
                .as("升级脚本应通过 information_schema 保证可重复执行")
                .contains("information_schema")
                .contains("prepare")
                .contains("execute");
    }

    @Test
    void mysqlProfileValidatesSchemaAndRunsUpgradeScript() throws Exception {
        String config = read("src", "main", "resources", "application-mysql.yml");
        assertThat(config).contains("ddl-auto: validate");
        assertThat(config).contains("classpath:db/mysql-schema-update.sql");
        assertThat(config).contains("mode: always");
    }

    private String read(String first, String... rest) throws Exception {
        Path path = Path.of(first, rest);
        return Files.readString(path, StandardCharsets.UTF_8);
    }
}
