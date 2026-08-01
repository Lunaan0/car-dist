package com.ruoyi.extend.ocpp;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.domain.DistChargingOrder;
import com.ruoyi.backend.entity.domain.DistChargingOrderSnapshot;
import com.ruoyi.backend.entity.domain.DistChargingPile;
import com.ruoyi.backend.entity.domain.DistChargingPileRealtime;
import com.ruoyi.backend.enums.OrderStatus;
import com.ruoyi.backend.enums.PileStatus;
import com.ruoyi.backend.mapper.DistChargingOrderMapper;
import com.ruoyi.backend.mapper.DistChargingPileMapper;
import com.ruoyi.backend.mapper.DistChargingPileRealtimeMapper;
import com.ruoyi.backend.service.DistChargingOrderSnapshotService;
import com.ruoyi.backend.service.IDistChargingStationService;
import com.ruoyi.backend.service.IDistChargingOrderService;
import com.ruoyi.extend.config.OcppProperties;
import com.ruoyi.extend.ocpp.config.OcppMeterBaselineRegistry;
import com.ruoyi.extend.ocpp.model.OcppCommandStatus;
import com.ruoyi.extend.ocpp.model.OcppMessageCodec;
import com.ruoyi.extend.ocpp.service.OcppMessageService;
import com.ruoyi.extend.ocpp.service.OcppCommandTracker;
import com.ruoyi.extend.ocpp.service.OcppSessionRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.TextMessage;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 验证 OCPP 报文到现有充电业务模型的关键转换规则。 */
@ExtendWith(MockitoExtension.class)
class OcppMessageServiceTest {

    @Mock private DistChargingPileMapper pileMapper;
    @Mock private DistChargingPileRealtimeMapper realtimeMapper;
    @Mock private DistChargingOrderMapper orderMapper;
    @Mock private DistChargingOrderSnapshotService snapshotService;
    @Mock private IDistChargingStationService stationService;
    @Mock private IDistChargingOrderService chargingOrderService;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private OcppSessionRegistry sessionRegistry;
    private OcppCommandTracker commandTracker;
    private OcppMessageService service;

    @BeforeEach
    void setUp() {
        OcppProperties properties = new OcppProperties();
        sessionRegistry = new OcppSessionRegistry();
        commandTracker = new OcppCommandTracker();
        service = new OcppMessageService(
            properties,
            new OcppMessageCodec(objectMapper),
            sessionRegistry,
            commandTracker,
            new OcppMeterBaselineRegistry(),
            pileMapper,
            realtimeMapper,
            orderMapper,
            snapshotService,
            stationService,
            chargingOrderService
        );
    }

    @Test
    void shouldKeepNewSessionResponseCacheWhenReplacedSessionCloses() {
        DistChargingPile pile = pile(1L);
        WebSocketSession oldSession = mock(WebSocketSession.class);
        WebSocketSession newSession = mock(WebSocketSession.class);
        when(oldSession.getId()).thenReturn("old-session");
        when(newSession.getId()).thenReturn("new-session");
        when(pileMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(pile));
        when(realtimeMapper.selectByPileId(1L)).thenReturn(null);

        assertTrue(service.registerSession("CP-001", oldSession));
        assertTrue(service.registerSession("CP-001", newSession));
        String heartbeat = "[2,\"heartbeat-1\",\"Heartbeat\",{}]";
        String response = service.handleCall("CP-001", heartbeat);

        service.unregisterSession("CP-001", "old-session");
        String retriedResponse = service.handleCall("CP-001", heartbeat);

        assertEquals(response, retriedResponse);
        verify(realtimeMapper).selectByPileId(1L);
        verify(realtimeMapper).insert(any(DistChargingPileRealtime.class));
    }

    @Test
    void shouldNeverSendOldSessionResponseToReplacementSession() throws Exception {
        WebSocketSession oldSession = mock(WebSocketSession.class);
        WebSocketSession newSession = mock(WebSocketSession.class);
        when(oldSession.getId()).thenReturn("old-session");
        when(newSession.getId()).thenReturn("new-session");
        when(newSession.isOpen()).thenReturn(true);
        sessionRegistry.register("CP-001", oldSession);
        sessionRegistry.register("CP-001", newSession);

        assertFalse(sessionRegistry.sendIfCurrent("CP-001", "old-session", "old-response"));
        assertTrue(sessionRegistry.sendIfCurrent("CP-001", "new-session", "new-response"));

        verify(oldSession, never()).sendMessage(any(TextMessage.class));
        verify(newSession).sendMessage(any(TextMessage.class));
    }

    @Test
    void shouldMapChargingStatusToOccupiedPileAndRefreshStationStatistics() throws Exception {
        DistChargingPile pile = pile(1L);
        when(pileMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(pile));
        when(realtimeMapper.selectByPileId(1L)).thenReturn(null);

        String response = service.handleCall("CP-001",
            "[2,\"status-1\",\"StatusNotification\",{\"connectorId\":1,\"status\":\"Charging\"}]");

        JsonNode frame = objectMapper.readTree(response);
        assertEquals(3, frame.get(0).asInt());
        assertEquals(PileStatus.OCCUPIED, pile.getStatus());
        verify(pileMapper).updateById(pile);
        verify(stationService).refreshPileStats(10L);
        verify(realtimeMapper).insert(any(DistChargingPileRealtime.class));
    }

    @Test
    void shouldNotReleasePileWhenAvailableArrivesBeforeBusinessOrderFinishes() throws Exception {
        DistChargingPile pile = pile(1L);
        pile.setStatus(PileStatus.OCCUPIED);
        DistChargingOrder order = new DistChargingOrder();
        order.setId(99L);
        order.setPileId(1L);
        order.setOrderStatus(OrderStatus.CHARGING);
        when(pileMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(pile));
        when(orderMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(order));
        when(realtimeMapper.selectByPileId(1L)).thenReturn(null);

        String response = service.handleCall("CP-001",
            "[2,\"status-available\",\"StatusNotification\",{\"connectorId\":1,\"status\":\"Available\"}]");

        assertEquals(3, objectMapper.readTree(response).get(0).asInt());
        assertEquals(PileStatus.OCCUPIED, pile.getStatus());
        verify(pileMapper, never()).updateById(pile);
    }

    @Test
    void shouldConvertAbsoluteMeterValueToOrderConsumption() throws Exception {
        DistChargingPile pile = pile(1L);
        DistChargingOrder order = new DistChargingOrder();
        order.setId(99L);
        order.setPileId(1L);
        order.setOrderStatus(OrderStatus.CHARGING);
        order.setStartTime(LocalDateTime.of(2026, 7, 24, 8, 0));

        when(pileMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(pile));
        when(orderMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(order));
        when(realtimeMapper.selectByPileId(1L)).thenReturn(null);
        when(snapshotService.getOne(any(LambdaQueryWrapper.class), eq(false))).thenReturn(null);
        when(orderMapper.update(any(), any())).thenReturn(1);

        String startResponse = service.handleCall("CP-001",
            "[2,\"start-1\",\"StartTransaction\",{\"connectorId\":1,\"idTag\":\"TOKEN001\",\"meterStart\":120000,\"timestamp\":\"2026-07-24T00:01:00Z\"}]");
        assertEquals(3, objectMapper.readTree(startResponse).get(0).asInt(), startResponse);
        String meterCall = "[2,\"meter-1\",\"MeterValues\",{\"connectorId\":1,\"transactionId\":99,\"meterValue\":[{\"timestamp\":\"2026-07-24T00:05:00Z\",\"sampledValue\":[{\"value\":\"123000\",\"measurand\":\"Energy.Active.Import.Register\",\"unit\":\"Wh\"},{\"value\":\"63\",\"measurand\":\"SoC\"}]}]}]";
        String response = service.handleCall("CP-001", meterCall);
        String retriedResponse = service.handleCall("CP-001", meterCall);

        ArgumentCaptor<DistChargingOrderSnapshot> snapshotCaptor = ArgumentCaptor.forClass(DistChargingOrderSnapshot.class);
        verify(snapshotService, times(2)).recordDeviceSnapshot(snapshotCaptor.capture());
        List<DistChargingOrderSnapshot> snapshots = snapshotCaptor.getAllValues();
        assertEquals(BigDecimal.ZERO, snapshots.get(0).getElectricityKwh());
        assertEquals(0, snapshots.get(1).getElectricityKwh().compareTo(new BigDecimal("3.000")),
            "实际累计电量=" + snapshots.get(1).getElectricityKwh());
        assertEquals(63, snapshots.get(1).getSoc());
        assertTrue(order.getDeviceTransactionActive());
        assertTrue(objectMapper.readTree(response).get(0).asInt() == 3);
        assertEquals(response, retriedResponse);
    }

    @Test
    void shouldRejectStartTransactionWithoutIdTag() throws Exception {
        DistChargingPile pile = pile(1L);
        when(pileMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(pile));

        String response = service.handleCall("CP-001",
            "[2,\"start-no-tag\",\"StartTransaction\",{\"connectorId\":1,\"meterStart\":0,\"timestamp\":\"2026-07-24T00:01:00Z\"}]");

        JsonNode frame = objectMapper.readTree(response);
        assertEquals(4, frame.get(0).asInt());
        assertEquals("PropertyConstraintViolation", frame.get(2).asText());
        verify(snapshotService, never()).recordDeviceSnapshot(any(DistChargingOrderSnapshot.class));
    }

    @Test
    void shouldSettleOrderAfterStopTransactionIsRecorded() throws Exception {
        DistChargingPile pile = pile(1L);
        DistChargingOrder order = new DistChargingOrder();
        order.setId(99L);
        order.setPileId(1L);
        order.setOrderStatus(OrderStatus.CHARGING);
        order.setDeviceTransactionActive(true);
        order.setStartTime(LocalDateTime.of(2026, 7, 24, 8, 0));
        DistChargingOrderSnapshot latest = new DistChargingOrderSnapshot();
        latest.setOrderId(99L);
        latest.setPileId(1L);
        latest.setVoltage(new BigDecimal("750"));
        latest.setCurrentA(new BigDecimal("160"));
        latest.setPowerKw(new BigDecimal("120"));
        latest.setSoc(27);
        latest.setElectricityKwh(new BigDecimal("6"));
        latest.setRecordTime(LocalDateTime.of(2026, 7, 24, 8, 9));
        when(pileMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(pile));
        when(orderMapper.selectById(99L)).thenReturn(order);
        when(snapshotService.getOne(any(LambdaQueryWrapper.class), eq(false))).thenReturn(latest);
        when(orderMapper.update(any(), any())).thenReturn(1);

        String response = service.handleCall("CP-001",
            "[2,\"stop-1\",\"StopTransaction\",{\"transactionId\":99,\"meterStop\":120000,\"timestamp\":\"2026-07-24T00:10:00Z\"}]");

        assertEquals(3, objectMapper.readTree(response).get(0).asInt(), response);
        assertFalse(order.getDeviceTransactionActive());
        ArgumentCaptor<DistChargingOrderSnapshot> snapshotCaptor =
            ArgumentCaptor.forClass(DistChargingOrderSnapshot.class);
        verify(snapshotService).recordDeviceSnapshot(snapshotCaptor.capture());
        assertEquals(0, snapshotCaptor.getValue().getVoltage().compareTo(new BigDecimal("750")));
        assertEquals(0, snapshotCaptor.getValue().getCurrentA().compareTo(new BigDecimal("160")));
        assertEquals(0, snapshotCaptor.getValue().getPowerKw().compareTo(new BigDecimal("120")));
        assertEquals(27, snapshotCaptor.getValue().getSoc());
        verify(chargingOrderService).finishDeviceStoppedOrder(99L);
    }

    @Test
    void shouldAcknowledgeLateStopTransactionAfterOfflineSettlement() throws Exception {
        DistChargingPile pile = pile(1L);
        DistChargingOrder order = new DistChargingOrder();
        order.setId(99L);
        order.setPileId(1L);
        order.setOrderStatus(OrderStatus.COMPLETED);
        when(pileMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(pile));
        when(orderMapper.selectById(99L)).thenReturn(order);

        String response = service.handleCall("CP-001",
            "[2,\"stop-late\",\"StopTransaction\",{\"transactionId\":99,\"meterStop\":120000,\"timestamp\":\"2026-07-24T00:10:00Z\"}]");

        assertEquals(3, objectMapper.readTree(response).get(0).asInt(), response);
        verify(snapshotService, never()).recordDeviceSnapshot(any(DistChargingOrderSnapshot.class));
        verify(chargingOrderService, never()).finishDeviceStoppedOrder(99L);
    }

    @Test
    void shouldIgnoreStaleTelemetryForRealtimeDisplay() throws Exception {
        DistChargingPile pile = pile(1L);
        DistChargingPileRealtime realtime = new DistChargingPileRealtime();
        realtime.setId(5L);
        realtime.setPileId(1L);
        realtime.setVoltage(new BigDecimal("500"));
        realtime.setUpdateTime(LocalDateTime.of(2026, 7, 25, 8, 0));
        when(pileMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(pile));
        when(realtimeMapper.selectByPileId(1L)).thenReturn(realtime);

        String response = service.handleCall("CP-001",
            "[2,\"meter-stale\",\"MeterValues\",{\"connectorId\":1,\"meterValue\":[{\"timestamp\":\"2026-07-24T00:05:00Z\",\"sampledValue\":[{\"value\":\"480\",\"measurand\":\"Voltage\",\"unit\":\"V\"}]}]}]");

        assertEquals(3, objectMapper.readTree(response).get(0).asInt());
        assertEquals(0, realtime.getVoltage().compareTo(new BigDecimal("500")));
        verify(realtimeMapper, never()).updateById(any(DistChargingPileRealtime.class));
        verify(realtimeMapper, never()).insert(any(DistChargingPileRealtime.class));
    }

    @Test
    void shouldRejectMeterValuesWhoseTransactionDoesNotMatchChargingOrder() throws Exception {
        DistChargingPile pile = pile(1L);
        DistChargingOrder order = new DistChargingOrder();
        order.setId(99L);
        order.setPileId(1L);
        order.setOrderStatus(OrderStatus.CHARGING);
        order.setStartTime(LocalDateTime.of(2026, 7, 24, 8, 0));

        when(pileMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(pile));
        when(orderMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(order));

        String response = service.handleCall("CP-001",
            "[2,\"meter-mismatch\",\"MeterValues\",{\"connectorId\":1,\"transactionId\":100,\"meterValue\":[{\"timestamp\":\"2026-07-24T00:05:00Z\",\"sampledValue\":[{\"value\":\"123000\",\"measurand\":\"Energy.Active.Import.Register\",\"unit\":\"Wh\"}]}]}]");

        JsonNode frame = objectMapper.readTree(response);
        assertEquals(4, frame.get(0).asInt());
        assertEquals("PropertyConstraintViolation", frame.get(2).asText());
        verify(snapshotService, times(0)).recordDeviceSnapshot(any(DistChargingOrderSnapshot.class));
    }

    @Test
    void shouldRecordCallResultWithoutSendingAProtocolReply() {
        commandTracker.register("command-1", "CP-001", "RemoteStartTransaction");

        String response = service.handleMessage("CP-001", "[3,\"command-1\",{\"status\":\"Accepted\"}]");

        assertNull(response);
        assertEquals(OcppCommandStatus.ACCEPTED,
            commandTracker.get("command-1").orElseThrow().status());
    }

    private DistChargingPile pile(Long id) {
        DistChargingPile pile = new DistChargingPile();
        pile.setId(id);
        pile.setStationId(10L);
        pile.setPileNo("CP-001");
        pile.setStatus(PileStatus.AVAILABLE);
        return pile;
    }
}
