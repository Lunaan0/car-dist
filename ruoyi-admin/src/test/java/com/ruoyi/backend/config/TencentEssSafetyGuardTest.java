package com.ruoyi.backend.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TencentEssSafetyGuardTest {

    @Test
    void simulationMustRequireExplicitEnvironmentAcknowledgement() {
        TencentEssProperties properties = new TencentEssProperties();
        properties.setSimulationEnabled(true);

        TencentEssSafetyGuard guard = new TencentEssSafetyGuard(properties, new MockEnvironment());

        assertThrows(IllegalStateException.class, guard::afterSingletonsInstantiated);
    }

    @Test
    void productionProfileMustRejectSimulationEvenWhenAcknowledged() {
        TencentEssProperties properties = new TencentEssProperties();
        properties.setSimulationEnabled(true);
        properties.setSimulationAllowed(true);
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("production");

        TencentEssSafetyGuard guard = new TencentEssSafetyGuard(properties, environment);

        assertThrows(IllegalStateException.class, guard::afterSingletonsInstantiated);
    }

    @Test
    void derivedProductionProfileMustAlsoRejectSimulation() {
        TencentEssProperties properties = new TencentEssProperties();
        properties.setSimulationEnabled(true);
        properties.setSimulationAllowed(true);
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("prod-cn");

        TencentEssSafetyGuard guard = new TencentEssSafetyGuard(properties, environment);

        assertThrows(IllegalStateException.class, guard::afterSingletonsInstantiated);
    }

    @Test
    void acknowledgedSimulationMayRunOutsideProduction() {
        TencentEssProperties properties = new TencentEssProperties();
        properties.setSimulationEnabled(true);
        properties.setSimulationAllowed(true);
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("local");

        TencentEssSafetyGuard guard = new TencentEssSafetyGuard(properties, environment);

        assertDoesNotThrow(guard::afterSingletonsInstantiated);
    }
}
