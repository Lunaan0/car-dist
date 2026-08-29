package com.ruoyi.backend.mq;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;

/** 无 eventId 的坏消息也必须落入应用侧诊断台账，并保留中文错误摘要。 */
class BusinessEventMalformedMessageServiceTest {

    @Test
    void invalidEnvelopeCreatesDiagnosticWithUtf8Preview() {
        BusinessEventMalformedMessageService service = spy(new BusinessEventMalformedMessageService());
        AtomicReference<BusinessEventMalformedMessage> saved = new AtomicReference<>();
        doReturn(null).when(service).getOne(any(), org.mockito.ArgumentMatchers.eq(false));
        doReturn(true).when(service).save(any(BusinessEventMalformedMessage.class));
        org.mockito.Mockito.doAnswer(invocation -> {
            saved.set(invocation.getArgument(0));
            return true;
        }).when(service).save(any(BusinessEventMalformedMessage.class));

        service.record("finance-ledger", "raw-message-1", "biz.car_order.invalid",
            "car.finance.ledger.v1", "{\"姓名\":\"张三\"}".getBytes(StandardCharsets.UTF_8), "缺少 eventId");

        BusinessEventMalformedMessage diagnostic = saved.get();
        assertNotNull(diagnostic);
        assertEquals("finance-ledger", diagnostic.getConsumerName());
        assertEquals("缺少 eventId", diagnostic.getErrorMessage());
        assertTrue(diagnostic.getBodyPreview().contains("张三"));
        assertEquals(1, diagnostic.getRetryCount());
        assertNotNull(diagnostic.getDeadLetterTime());
    }
}
