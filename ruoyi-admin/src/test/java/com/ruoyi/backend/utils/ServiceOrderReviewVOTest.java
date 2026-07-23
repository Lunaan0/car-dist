package com.ruoyi.backend.utils;

import com.ruoyi.backend.entity.vo.ServiceOrderReviewVO;
import org.junit.jupiter.api.Test;

import java.sql.Timestamp;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ServiceOrderReviewVOTest {

    @Test
    void shouldBuildVisibleReviewAndHideMissingOrDeletedReview() {
        LocalDateTime reviewTime = LocalDateTime.of(2026, 7, 20, 10, 28);

        ServiceOrderReviewVO review = ServiceOrderReviewVO.fromOrder(
            "MAINTENANCE", 100L, "1", "0", 5, "服务很好", reviewTime);

        assertEquals(100L, review.getId());
        assertEquals("MAINTENANCE", review.getOrderType());
        assertEquals(100L, review.getOrderId());
        assertEquals(5, review.getScore());
        assertEquals("服务很好", review.getContent());
        assertEquals(Timestamp.valueOf(reviewTime), review.getCreateTime());
        assertNull(ServiceOrderReviewVO.fromOrder("RESCUE", 101L, "0", "0", 5, "未评价", reviewTime));
        assertNull(ServiceOrderReviewVO.fromOrder("RESCUE", 102L, "1", "1", 5, "已删除", reviewTime));
    }
}
