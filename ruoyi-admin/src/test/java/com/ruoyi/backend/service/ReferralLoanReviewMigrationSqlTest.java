package com.ruoyi.backend.service;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** 校验贷款推荐审核字段的数据库升级脚本不会退化为不可重复执行的裸 DDL。 */
class ReferralLoanReviewMigrationSqlTest {

    private static final Path MIGRATION = Path.of("..", "sql", "upgrade",
        "V20261006__repair_referral_loan_application_review_schema.sql");

    @Test
    void migrationShouldBeIdempotentAndCoverBothLoanReviewTables() throws IOException {
        String sql = Files.readString(MIGRATION, StandardCharsets.UTF_8);

        assertContains(sql, "migration_v20261006_repair_referral_loan_review");
        assertContains(sql, "TABLE_NAME = 'dist_loan_referral_benefit'");
        assertContains(sql, "TABLE_NAME = 'dist_loan_settlement_case'");
        assertContains(sql, "COLUMN_NAME = 'submitted_time'");
        assertContains(sql, "COLUMN_NAME = 'reviewed_by'");
        assertContains(sql, "COLUMN_NAME = 'reviewed_time'");
        assertContains(sql, "COLUMN_NAME = 'reject_reason'");
        assertContains(sql, "idx_loan_benefit_owner_status");
        assertContains(sql, "MODIFY COLUMN loan_order_id BIGINT NULL");
        assertContains(sql, "MODIFY COLUMN trigger_source_order_id BIGINT NULL");
    }

    private void assertContains(String sql, String contract) {
        assertTrue(sql.contains(contract), () -> "贷款审核迁移脚本缺少结构约束: " + contract);
    }
}
