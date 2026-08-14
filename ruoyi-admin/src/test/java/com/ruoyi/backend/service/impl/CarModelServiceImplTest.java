package com.ruoyi.backend.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.vo.CarModelVo;
import com.ruoyi.backend.enums.CarStatus;
import com.ruoyi.backend.mapper.CarModelMapper;
import com.ruoyi.backend.service.ICarSalePackageService;
import com.ruoyi.backend.service.ICarVariantService;
import com.ruoyi.backend.service.PriceCalculateService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;

@ExtendWith(MockitoExtension.class)
class CarModelServiceImplTest {

    @Mock
    private CarModelMapper carModelMapper;

    @Mock
    private PriceCalculateService priceCalculateService;

    @Mock
    private ICarVariantService carVariantService;

    @Mock
    private ICarSalePackageService carSalePackageService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void shouldKeepDifferentVariantsAsSeparateListRowsAndUseVariantPriceForMonthlyPayment() {
        CarModelVo firstVariant = new CarModelVo();
        firstVariant.setId(1L);
        firstVariant.setName("星润 S7");
        firstVariant.setStatus(CarStatus.NEW);
        firstVariant.setMinPriceCents(15990000L);
        firstVariant.setDisplayVariantId(1L);
        firstVariant.setDisplayVariantName("智享版");
        firstVariant.setDisplayPriceCents(15990000L);

        CarModelVo secondVariant = new CarModelVo();
        secondVariant.setId(1L);
        secondVariant.setName("星润 S7");
        secondVariant.setStatus(CarStatus.NEW);
        secondVariant.setMinPriceCents(15990000L);
        secondVariant.setDisplayVariantId(2L);
        secondVariant.setDisplayVariantName("酷睿版");
        secondVariant.setDisplayPriceCents(17990000L);

        Page<CarModelVo> mapperPage = new Page<>(1, 5);
        mapperPage.setRecords(List.of(firstVariant, secondVariant));
        when(carModelMapper.getList(any(Page.class), eq(0))).thenReturn(mapperPage);
        when(priceCalculateService.getMinMonthlyPaymentCents(15990000L)).thenReturn(300000L);
        when(priceCalculateService.getMinMonthlyPaymentCents(17990000L)).thenReturn(340000L);

        CarModelServiceImpl service = new CarModelServiceImpl(
            priceCalculateService,
            carVariantService,
            carSalePackageService,
            objectMapper
        );
        ReflectionTestUtils.setField(service, "baseMapper", carModelMapper);

        IPage<CarModelVo> result = service.getList(0, null, null);

        verify(carModelMapper).getList(any(Page.class), eq(0));
        assertEquals(2, result.getRecords().size());
        assertSame(firstVariant, result.getRecords().get(0));
        assertSame(secondVariant, result.getRecords().get(1));
        assertEquals(1L, result.getRecords().get(0).getVariantId());
        assertEquals(2L, result.getRecords().get(1).getVariantId());
        assertEquals(300000L, result.getRecords().get(0).getMonthlyPayment());
        assertEquals(340000L, result.getRecords().get(1).getMonthlyPayment());
    }
}
