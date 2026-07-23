package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.ruoyi.backend.entity.domain.DistChargingOrder;
import com.ruoyi.backend.entity.domain.DistChargingOrderSnapshot;
import com.ruoyi.backend.entity.domain.DistChargingStation;
import com.ruoyi.backend.entity.dto.ChargingOrderReviewDTO;
import com.ruoyi.backend.enums.OrderStatus;
import com.ruoyi.backend.mapper.DistChargingOrderMapper;
import com.ruoyi.backend.service.IDistChargingOrderSnapshotService;
import com.ruoyi.backend.service.IDistChargingPileService;
import com.ruoyi.backend.service.IDistChargingStationService;
import com.ruoyi.common.exception.ServiceException;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DistChargingOrderServiceImplTest {

    @Mock private DistChargingOrderMapper orderMapper;
    @Mock private IDistChargingPileService chargingPileService;
    @Mock private IDistChargingStationService chargingStationService;
    @Mock private IDistChargingOrderSnapshotService snapshotService;

    private DistChargingOrderServiceImpl service;

    @BeforeAll
    static void initializeMybatisMetadata() {
        TableInfoHelper.initTableInfo(
            new MapperBuilderAssistant(new MybatisConfiguration(), "charging-order-test"),
            DistChargingOrder.class
        );
    }

    @BeforeEach
    void setUp() {
        service = new DistChargingOrderServiceImpl(chargingPileService, chargingStationService, snapshotService);
        ReflectionTestUtils.setField(service, "baseMapper", orderMapper);
    }

    @Test
    void shouldNotReleasePileWhenFinishStateChangedConcurrently() {
        LocalDateTime startTime = LocalDateTime.now().minusMinutes(30);
        DistChargingOrder order = new DistChargingOrder();
        order.setId(1L);
        order.setUserId(10L);
        order.setStationId(20L);
        order.setPileId(30L);
        order.setStartTime(startTime);
        order.setParkingFee(BigDecimal.ZERO);
        order.setOrderStatus(OrderStatus.CHARGING);

        DistChargingOrderSnapshot snapshot = new DistChargingOrderSnapshot();
        snapshot.setPileId(30L);
        snapshot.setRecordTime(startTime.plusMinutes(30));
        snapshot.setElectricityKwh(BigDecimal.TEN);

        DistChargingStation station = new DistChargingStation();
        station.setId(20L);
        station.setElectricityFee(BigDecimal.ONE);
        station.setServiceFee(BigDecimal.ONE);

        when(orderMapper.selectById(1L)).thenReturn(order);
        when(snapshotService.getOne(any(Wrapper.class), eq(false))).thenReturn(snapshot);
        when(chargingStationService.getById(20L)).thenReturn(station);
        when(orderMapper.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(0);

        assertThrows(ServiceException.class, () -> service.finishAppOrder(10L, 1L));
        verify(chargingPileService, never()).update(any(LambdaUpdateWrapper.class));
    }

    @Test
    void shouldRejectReviewWhenAnotherRequestSubmittedFirst() {
        DistChargingOrder order = new DistChargingOrder();
        order.setId(2L);
        order.setUserId(10L);
        order.setOrderStatus(OrderStatus.COMPLETED);
        when(orderMapper.selectById(2L)).thenReturn(order);
        when(orderMapper.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(0);

        ChargingOrderReviewDTO dto = new ChargingOrderReviewDTO();
        dto.setScore(5);
        dto.setContent("充电正常");

        assertThrows(ServiceException.class, () -> service.reviewAppOrder(10L, 2L, dto));
    }
}
