package com.ruoyi.backend.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.vo.CarModelVo;
import com.ruoyi.backend.service.ICarModelService;
import com.ruoyi.backend.service.PriceCalculateService;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CarModelControllerTest {

    @Test
    void shouldBoundLegacyListQuery() {
        ICarModelService carModelService = mock(ICarModelService.class);
        CarModelController controller = new CarModelController(carModelService, mock(PriceCalculateService.class));
        Page<CarModelVo> page = new Page<>(1, 1000);
        page.setRecords(Collections.emptyList());
        when(carModelService.getList(0, 1, 1000)).thenReturn(page);

        assertEquals(Collections.emptyList(), controller.getList(0).getData());
        verify(carModelService).getList(eq(0), eq(1), eq(1000));
    }
}
