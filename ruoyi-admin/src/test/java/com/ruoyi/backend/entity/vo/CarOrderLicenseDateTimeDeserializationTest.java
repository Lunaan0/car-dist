package com.ruoyi.backend.entity.vo;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.ruoyi.backend.entity.dto.CarOrderLicenseProgressDTO;
import com.ruoyi.backend.entity.dto.CarOrderLicenseSelectionDTO;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CarOrderLicenseDateTimeDeserializationTest {

    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @Test
    void shouldDeserializeProgressExpectedFinishTime() throws Exception {
        String json = "{\"expectedFinishTime\":\"2026-08-05 00:00:00\"}";

        CarOrderLicenseProgressDTO dto = objectMapper.readValue(json, CarOrderLicenseProgressDTO.class);

        assertEquals(LocalDateTime.of(2026, 8, 5, 0, 0), dto.getExpectedFinishTime());
    }

    @Test
    void shouldDeserializeSelectionTime() throws Exception {
        String json = "{\"selectionTime\":\"2026-08-04 00:00:00\"}";

        CarOrderLicenseSelectionDTO dto = objectMapper.readValue(json, CarOrderLicenseSelectionDTO.class);

        assertEquals(LocalDateTime.of(2026, 8, 4, 0, 0), dto.getSelectionTime());
    }
}
