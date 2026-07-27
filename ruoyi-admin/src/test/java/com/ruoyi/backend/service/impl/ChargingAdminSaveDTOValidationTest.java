package com.ruoyi.backend.service.impl;

import com.ruoyi.backend.entity.dto.ChargingPileAdminSaveDTO;
import com.ruoyi.backend.entity.dto.ChargingStationAdminSaveDTO;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies the DTO validation applied by the charging administration endpoints. */
class ChargingAdminSaveDTOValidationTest {

    private static Validator validator;

    @BeforeAll
    static void createValidator() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void shouldRejectStationWithoutRequiredIdentityFields() {
        assertFalse(validator.validate(new ChargingStationAdminSaveDTO()).isEmpty());
    }

    @Test
    void shouldRejectPileWithoutRequiredConfiguration() {
        assertFalse(validator.validate(new ChargingPileAdminSaveDTO()).isEmpty());
    }

    @Test
    void shouldAcceptMinimumValidPileConfiguration() {
        ChargingPileAdminSaveDTO dto = new ChargingPileAdminSaveDTO();
        dto.setStationId(1L);
        dto.setPileNo("P-001");
        dto.setChargeType(1);
        dto.setCurrentType(1);
        dto.setInterfaceType(1);
        dto.setStatus(1);

        assertTrue(validator.validate(dto).isEmpty());
    }
}
