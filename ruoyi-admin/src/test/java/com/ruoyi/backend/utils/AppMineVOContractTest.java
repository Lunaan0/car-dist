package com.ruoyi.backend.utils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.vo.AppMineVO;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppMineVOContractTest {

    @Test
    void shouldSerializeRawFactsWithoutDuplicateDisplayFields() {
        AppMineVO mine = AppMineVO.builder()
            .userCard(AppMineVO.UserCardVO.builder()
                .id(8L)
                .username("测试用户")
                .roleType("owner")
                .build())
            .orderTracking(AppMineVO.OrderTrackingVO.builder()
                .currentStep(2)
                .orderStatus("processing")
                .build())
            .referralProgress(AppMineVO.ReferralProgressVO.builder()
                .carReferralCnt(2)
                .carDeliveredCnt(1)
                .milestoneTarget(10)
                .singleTotalCents(500_000L)
                .build())
            .marketingManagerCard(AppMineVO.MarketingManagerCardVO.builder()
                .isMarketingMgr(true)
                .contractSigned(false)
                .build())
            .build();

        JsonNode json = new ObjectMapper().valueToTree(mine);

        assertTrue(json.has("userCard"));
        assertEquals("测试用户", json.path("userCard").path("username").asText());
        assertEquals(2, json.path("orderTracking").path("currentStep").asInt());
        assertEquals("processing", json.path("orderTracking").path("orderStatus").asText());
        assertTrue(json.has("referralProgress"));
        assertTrue(json.path("marketingManagerCard").path("isMarketingMgr").asBoolean());
        assertFalse(json.path("marketingManagerCard").path("contractSigned").asBoolean());
        assertFalse(json.path("userCard").has("roleText"));
        assertFalse(json.path("referralProgress").has("progressText"));
        assertFalse(json.path("referralProgress").has("singleRewardText"));
        assertFalse(json.path("marketingManagerCard").has("statusText"));
        assertFalse(json.path("marketingManagerCard").has("actionText"));
        assertFalse(json.has("user"));
        assertFalse(json.has("referralReward"));
    }
}
