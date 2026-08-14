package com.ruoyi.backend.service.impl;

import com.ruoyi.backend.entity.dto.CarOrderLicenseArchiveDTO;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class CarOrderLicenseArchiveDTOValidationTest {

    private static Validator validator;

    @BeforeAll
    static void createValidator() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void acceptsArchiveWithoutRepeatingFeesSavedOnOrder() {
        CarOrderLicenseArchiveDTO dto = new CarOrderLicenseArchiveDTO();
        dto.setLicenseId(88L);
        dto.setDrivingLicenseNo("DL-20260805");
        dto.setDrivingLicenseObjectKey("license/88/archive/driving-license.jpg");
        dto.setRegistrationArchiveObjectKey("license/88/archive/registration.zip");

        assertTrue(validator.validate(dto).isEmpty());
    }
}
