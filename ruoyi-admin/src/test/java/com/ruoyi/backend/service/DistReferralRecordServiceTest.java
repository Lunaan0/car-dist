package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

class DistReferralRecordServiceTest {

    @BeforeAll
    static void initializeMybatisMetadata() {
        TableInfoHelper.initTableInfo(
            new MapperBuilderAssistant(new MybatisConfiguration(), "referral-record-test"), DistReferralRecord.class);
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void shouldCountPendingStageWithStoreSignAndCarDeliveryFacts() {
        DistReferralRecordService service = spy(new DistReferralRecordService());
        doReturn(4L).when(service).count(any(Wrapper.class));

        assertEquals(4, service.countByBusinessStage(8L, "pending"));
        assertThrows(IllegalArgumentException.class, () -> service.countByBusinessStage(8L, "unknown"));

        ArgumentCaptor<Wrapper<DistReferralRecord>> captor = ArgumentCaptor.forClass(Wrapper.class);
        verify(service).count(captor.capture());
        String sql = captor.getValue().getCustomSqlSegment();
        assertTrue(sql.contains("referrer_id"));
        assertTrue(sql.contains("referral_type"));
        assertTrue(sql.contains("store_signed"));
        assertTrue(sql.contains("delivery_bonus_paid"));
        assertTrue(sql.contains("status"));
    }

    @Test
    void shouldNormalizeStoreAndCarBusinessStatuses() {
        DistReferralRecordService service = new DistReferralRecordService();

        assertEquals("pending_sign", service.resolveBusinessStatus(record("store", null, null, 0, null)));
        assertEquals("signed", service.resolveBusinessStatus(record("store", null, null, 1, null)));
        assertEquals("pending_order", service.resolveBusinessStatus(record("car", "pending", null, null, 0)));
        assertEquals("ordered", service.resolveBusinessStatus(record("car", "pending", 100L, null, 0)));
        assertEquals("delivered", service.resolveBusinessStatus(record("car", "ordered", 100L, null, 1)));
        assertEquals("cancelled", service.resolveBusinessStatus(record("car", "cancelled", 100L, null, 1)));
    }

    private DistReferralRecord record(String type,
                                      String status,
                                      Long orderId,
                                      Integer storeSigned,
                                      Integer deliveryBonusPaid) {
        DistReferralRecord record = new DistReferralRecord();
        record.setReferralType(type);
        record.setStatus(status);
        record.setOrderId(orderId);
        record.setStoreSigned(storeSigned);
        record.setDeliveryBonusPaid(deliveryBonusPaid);
        return record;
    }
}
