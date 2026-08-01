package com.ruoyi.extend.ocpp;

import com.ruoyi.extend.ocpp.config.OcppMeterBaselineRegistry;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OcppMeterBaselineRegistryTest {

    @Test
    void shouldConvertAbsoluteMeterReadingToOrderConsumption() {
        OcppMeterBaselineRegistry registry = new OcppMeterBaselineRegistry();
        registry.rememberStart(100L, new BigDecimal("125.500"), BigDecimal.ZERO);

        BigDecimal consumption = registry.resolveConsumption(100L, new BigDecimal("128.750"), null);

        assertEquals(new BigDecimal("3.250"), consumption);
    }

    @Test
    void shouldRecoverBaselineFromLatestSnapshotAfterRestart() {
        OcppMeterBaselineRegistry registry = new OcppMeterBaselineRegistry();

        BigDecimal consumption = registry.resolveConsumption(100L, new BigDecimal("131.000"), new BigDecimal("4.500"));

        assertEquals(new BigDecimal("4.500"), consumption);
    }

    @Test
    void shouldNotResetBaselineForDuplicateStartOnSameConnection() {
        OcppMeterBaselineRegistry registry = new OcppMeterBaselineRegistry();
        registry.rememberStart(100L, new BigDecimal("120.000"), BigDecimal.ZERO);
        assertEquals(new BigDecimal("3.000"),
            registry.resolveConsumption(100L, new BigDecimal("123.000"), BigDecimal.ZERO));

        registry.rememberStart(100L, new BigDecimal("120.000"), new BigDecimal("3.000"));

        assertEquals(new BigDecimal("4.000"),
            registry.resolveConsumption(100L, new BigDecimal("124.000"), new BigDecimal("3.000")));
    }

    @Test
    void shouldContinueAccumulationWhenSimulatorRestartsAfterDisconnect() {
        OcppMeterBaselineRegistry registry = new OcppMeterBaselineRegistry();
        registry.rememberStart(100L, BigDecimal.ZERO, BigDecimal.ZERO);
        assertEquals(new BigDecimal("2.000"),
            registry.resolveConsumption(100L, new BigDecimal("2.000"), BigDecimal.ZERO));

        registry.markDisconnected(100L);
        registry.rememberStart(100L, BigDecimal.ZERO, new BigDecimal("2.000"));

        assertEquals(new BigDecimal("3.000"),
            registry.resolveConsumption(100L, new BigDecimal("1.000"), new BigDecimal("2.000")));
    }
}
