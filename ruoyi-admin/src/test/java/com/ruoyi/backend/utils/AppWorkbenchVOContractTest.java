package com.ruoyi.backend.utils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.vo.AppWorkbenchVO;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AppWorkbenchVOContractTest {

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @Test
    void shouldKeepExistingWorkbenchDisplayContract() {
        AppWorkbenchVO.OverviewVO overview = AppWorkbenchVO.OverviewVO.builder()
            .todayPerformanceCents(12_300L)
            .todayPerformanceText("123.00")
            .pendingLeadCount(4)
            .build();
        AppWorkbenchVO.ReminderCardVO reminder = AppWorkbenchVO.ReminderCardVO.builder()
            .code("maintenance")
            .title("保养即将到期")
            .count(2)
            .windowText("剩余500km内")
            .build();
        AppWorkbenchVO.ShortcutVO shortcut = AppWorkbenchVO.ShortcutVO.builder()
            .code("lead_manage")
            .title("线索管理")
            .subtitle("线索跟进")
            .badgeCount(4)
            .build();
        AppWorkbenchVO.ActivityVO activity = AppWorkbenchVO.ActivityVO.builder()
            .type("lead")
            .title("新线索已转订单")
            .subtitle("张先生 13800000000")
            .status("ordered")
            .statusText("已下单")
            .businessId(100L)
            .actionTime(LocalDateTime.of(2026, 7, 20, 10, 28))
            .actionTimeText("10:28")
            .build();

        JsonNode overviewJson = objectMapper.valueToTree(overview);
        JsonNode reminderJson = objectMapper.valueToTree(reminder);
        JsonNode shortcutJson = objectMapper.valueToTree(shortcut);
        JsonNode activityJson = objectMapper.valueToTree(activity);

        assertEquals(12_300L, overviewJson.path("todayPerformanceCents").asLong());
        assertEquals("123.00", overviewJson.path("todayPerformanceText").asText());
        assertEquals("保养即将到期", reminderJson.path("title").asText());
        assertEquals("剩余500km内", reminderJson.path("windowText").asText());
        assertEquals("线索管理", shortcutJson.path("title").asText());
        assertEquals("线索跟进", shortcutJson.path("subtitle").asText());
        assertEquals("新线索已转订单", activityJson.path("title").asText());
        assertEquals("张先生 13800000000", activityJson.path("subtitle").asText());
        assertEquals("已下单", activityJson.path("statusText").asText());
        assertEquals("10:28", activityJson.path("actionTimeText").asText());
    }
}
