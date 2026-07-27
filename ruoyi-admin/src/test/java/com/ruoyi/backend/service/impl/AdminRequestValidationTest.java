package com.ruoyi.backend.service.impl;

import com.ruoyi.backend.entity.dto.DistEquityGrantSaveDTO;
import com.ruoyi.backend.entity.dto.DistMaterialAdminSaveDTO;
import com.ruoyi.backend.entity.dto.DistMaterialAuditDTO;
import com.ruoyi.backend.entity.dto.DistMaterialOfflineDTO;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdminRequestValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void shouldRejectInvalidMaterialRequests() {
        assertFalse(validator.validate(new DistMaterialAdminSaveDTO()).isEmpty());

        DistMaterialAuditDTO auditDTO = new DistMaterialAuditDTO();
        auditDTO.setId(1L);
        auditDTO.setAuditStatus("3");
        assertFalse(validator.validate(auditDTO).isEmpty());

        DistMaterialOfflineDTO offlineDTO = new DistMaterialOfflineDTO();
        offlineDTO.setId(1L);
        offlineDTO.setOfflineReason(" ");
        assertFalse(validator.validate(offlineDTO).isEmpty());
    }

    @Test
    void shouldRejectInvalidEquityAmountsAndAcceptSharedValidFields() {
        DistEquityGrantSaveDTO invalid = new DistEquityGrantSaveDTO();
        invalid.setEquityAmount(new BigDecimal("-0.01"));
        assertFalse(validator.validate(invalid).isEmpty());

        DistEquityGrantSaveDTO valid = new DistEquityGrantSaveDTO();
        valid.setEquityAmount(BigDecimal.ZERO);
        valid.setOptionAmount(BigDecimal.ZERO);
        valid.setShareQuantity(BigDecimal.ZERO);
        valid.setEffectiveDate(LocalDate.now());
        valid.setLockMonths(0);
        assertTrue(validator.validate(valid).isEmpty());
    }
}
