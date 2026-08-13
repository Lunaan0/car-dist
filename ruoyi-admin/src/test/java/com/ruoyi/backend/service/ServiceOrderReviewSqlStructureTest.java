package com.ruoyi.backend.service;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServiceOrderReviewSqlStructureTest {

    @Test
    void shouldDeclareInlineReviewFieldsAndManagementPermissions() throws IOException {
        Path migration = Path.of("..", "sql", "dist_service_order_review.sql");
        String sql = Files.readString(migration, StandardCharsets.UTF_8);

        assertTrue(sql.contains("ALTER TABLE `dist_maintenance_order`"));
        assertTrue(sql.contains("ALTER TABLE `dist_rescue_order`"));
        // 迁移语句被放在 MySQL 动态 SQL 字符串中，单引号必须写成两个单引号。
        assertTrue(sql.contains("`reviewed` CHAR(1) NOT NULL DEFAULT ''0''"));
        assertTrue(sql.contains("`review_score` TINYINT"));
        assertTrue(sql.contains("`review_content` VARCHAR(500)"));
        assertTrue(sql.contains("`review_images` JSON"));
        assertTrue(sql.contains("`review_time` DATETIME"));
        assertFalse(sql.matches("(?is).*CREATE\\s+TABLE(?:\\s+IF\\s+NOT\\s+EXISTS)?\\s+`?dist_service_order_review`?.*"));
        assertTrue(sql.contains("dist:service-order-review:list"));
        assertTrue(sql.contains("dist:service-order-review:query"));
        assertTrue(sql.contains("21017"));
        assertTrue(sql.contains("21168"));
        assertTrue(sql.contains("21215"));
    }
}
