package com.ruoyi.backend.mq;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 派生事件必须与其来源事件一起迁移，避免灰度配置制造无人处理的 Outbox 积压。 */
class BusinessEventHandlerRegistryTest {

    @Test
    void rejectsContractMigrationWhenStoreProjectionRefreshIsMissing() {
        DistMqProperties properties = enabledProperties("CONTRACT_SIGNED");

        assertThrows(IllegalStateException.class, () -> registry(properties).validateAndRegister());
    }

    @Test
    void acceptsContractMigrationWithItsRequiredRefreshEvent() {
        DistMqProperties properties = enabledProperties("CONTRACT_SIGNED", "INCOME_PROJECTION_REFRESH_REQUESTED");

        assertDoesNotThrow(() -> registry(properties).validateAndRegister());
    }

    private DistMqProperties enabledProperties(String... eventTypes) {
        DistMqProperties properties = new DistMqProperties();
        properties.setEnabled(true);
        properties.setPublisherEnabled(true);
        properties.setMigratedEventTypes(new java.util.LinkedHashSet<>(List.of(eventTypes)));
        return properties;
    }

    private BusinessEventHandlerRegistry registry(DistMqProperties properties) {
        List<BusinessEventHandler> handlers = BusinessEventRouting.consumerNames().stream().map(consumerName -> {
            BusinessEventHandler handler = mock(BusinessEventHandler.class);
            when(handler.consumerName()).thenReturn(consumerName);
            when(handler.supportedEventTypes()).thenReturn(BusinessEventRouting.eventTypes(consumerName));
            return handler;
        }).toList();
        return new BusinessEventHandlerRegistry(handlers, properties);
    }
}
