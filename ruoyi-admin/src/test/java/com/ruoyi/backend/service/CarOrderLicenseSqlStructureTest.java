package com.ruoyi.backend.service;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

class CarOrderLicenseSqlStructureTest {

    @Test
    void shouldCreateSingleLicenseHandlingRecordAndManagementMenus() throws IOException {
        Path migration = Path.of("..", "sql", "car_order_license.sql");
        String sql = Files.readString(migration, StandardCharsets.UTF_8);

        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS `car_order_license`"));
        assertTrue(sql.contains("`order_id` BIGINT NOT NULL"));
        assertTrue(sql.contains("UNIQUE KEY `uk_car_order_license_order_id` (`order_id`)"));
        assertTrue(sql.contains("`material_urls` JSON"));
        assertTrue(sql.contains("`acceptance_voucher_url` VARCHAR(500)"));
        assertTrue(sql.contains("`driving_license_url` VARCHAR(500)"));
        assertTrue(sql.contains("`registration_archive_urls` JSON"));
        assertTrue(sql.contains("dist:car-order-license:list"));
        assertTrue(sql.contains("dist:car-order-license:edit"));
        assertTrue(sql.contains("dist:car-order-license:stats"));
    }
}
