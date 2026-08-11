package com.ruoyi.backend.utils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.vo.AppReferralIncomeVO;
import com.ruoyi.backend.entity.vo.AppReferralManagerVO;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppReferralVOContractTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void shouldSerializeIncomeRawFactsWithoutBackendDisplayFields() {
        AppReferralIncomeVO.ReferralRecordVO record = AppReferralIncomeVO.ReferralRecordVO.builder()
            .id(10001L)
            .referralType("car")
            .status("ordered")
            .orderBonusCents(200_000L)
            .orderBonusPaid(true)
            .deliveryBonusCents(300_000L)
            .deliveryBonusPaid(false)
            .totalBonusCents(500_000L)
            .bonusPaid(false)
            .settleStatus("partial")
            .build();
        AppReferralIncomeVO income = AppReferralIncomeVO.builder()
            .profileCard(AppReferralIncomeVO.ProfileCardVO.builder()
                .userId(8L)
                .username("测试推广员")
                .promotionCode("LC0008")
                .distributorStatus("effective")
                .ownerType("pure_promotion")
                .build())
            .referralRecordCount(28)
            .totalIncomeCents(1_580_000L)
            .milestoneProgress(AppReferralIncomeVO.MilestoneProgressVO.builder()
                .currentCount(5)
                .targetCount(10)
                .claimStatus("pending")
                .milestoneType("clear_loan")
                .carPriceLimitCents(20_000_000L)
                .usedOnce(true)
                .postMilestoneMode("cash_only")
                .build())
            .build();

        JsonNode json = objectMapper.valueToTree(income);
        JsonNode recordJson = objectMapper.valueToTree(record);

        assertEquals(28, json.path("referralRecordCount").asInt());
        assertEquals(1_580_000L, json.path("totalIncomeCents").asLong());
        assertEquals("pure_promotion", json.path("profileCard").path("ownerType").asText());
        assertTrue(json.path("milestoneProgress").path("usedOnce").isBoolean());
        assertTrue(recordJson.path("orderBonusPaid").isBoolean());
        assertTrue(recordJson.path("orderBonusPaid").asBoolean());
        assertFalse(recordJson.path("deliveryBonusPaid").asBoolean());
        assertFalse(json.has("referralRecords"));
        assertFalse(json.has("ownerTypeTabs"));
        assertFalse(json.has("shareAction"));
        assertFalse(json.path("profileCard").has("statusText"));
        assertFalse(json.path("milestoneProgress").has("progressText"));
        assertFalse(json.path("milestoneProgress").has("progressPercent"));
        assertFalse(recordJson.has("statusText"));
        assertFalse(recordJson.has("orderBonusText"));
    }

    @Test
    void shouldSerializeManagerFlagsAndPromotionActions() {
        AppReferralManagerVO manager = AppReferralManagerVO.builder()
            .managerCard(AppReferralManagerVO.ManagerCardVO.builder()
                .isMarketingMgr(true)
                .mgrStatus("effective")
                .mgrOrderCount(4)
                .mgrTargetCount(3)
                .contractSigned(false)
                .managerBonusCents(100_000L)
                .effective(true)
                .build())
            .teamOverview(AppReferralManagerVO.TeamOverviewVO.builder()
                .monthlyManagerBonusCents(300_000L)
                .teamTotalCount(4)
                .directTeamCount(2)
                .build())
            .teamMemberList(List.of(AppReferralManagerVO.TeamMemberVO.builder()
                .userId(18L)
                .roleType("owner")
                .branchRewardCents(200_000L)
                .peerManagerStop(false)
                .build()))
            .promotionProgress(AppReferralManagerVO.PromotionProgressVO.builder()
                .step1Reached(true)
                .step2Signed(false)
                .step3Effective(false)
                .build())
            .primaryAction(AppReferralManagerVO.PrimaryActionVO.builder()
                .action("prepare_contract")
                .text("准备签署合同")
                .build())
            .build();

        JsonNode json = objectMapper.valueToTree(manager);

        assertTrue(json.path("managerCard").path("isMarketingMgr").isBoolean());
        assertTrue(json.path("managerCard").path("isMarketingMgr").asBoolean());
        assertTrue(json.path("managerCard").path("contractSigned").isBoolean());
        assertFalse(json.path("managerCard").path("contractSigned").asBoolean());
        assertTrue(json.path("teamMemberList").path(0).path("peerManagerStop").isBoolean());
        assertTrue(json.path("promotionProgress").path("step1Reached").asBoolean());
        assertFalse(json.path("promotionProgress").path("step2Signed").asBoolean());
        assertFalse(json.path("promotionProgress").path("step3Effective").asBoolean());
        assertEquals("prepare_contract", json.path("primaryAction").path("action").asText());
        assertFalse(json.path("managerCard").has("statusText"));
        assertFalse(json.path("managerCard").has("managerBonusText"));
        assertFalse(json.path("teamOverview").has("monthlyManagerBonusText"));
        assertFalse(json.path("teamMemberList").path(0).has("roleText"));
        assertFalse(json.path("teamMemberList").path(0).has("branchRewardText"));
    }
}
