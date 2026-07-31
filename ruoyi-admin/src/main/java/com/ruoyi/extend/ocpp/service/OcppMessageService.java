package com.ruoyi.extend.ocpp.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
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
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.extend.config.OcppProperties;
import com.ruoyi.extend.ocpp.model.OcppMessageCodec;
import com.ruoyi.extend.ocpp.model.OcppCallError;
import com.ruoyi.extend.ocpp.model.OcppCallResult;
import com.ruoyi.extend.ocpp.config.OcppMeterBaselineRegistry;
import com.ruoyi.extend.ocpp.exceptions.OcppProtocolException;
import com.ruoyi.extend.ocpp.model.OcppCall;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.WebSocketSession;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * OCPP 1.6J 业务报文处理服务。
 *
 * <p>一期约定每个业务充电桩对应一个 OCPP chargePointId，且该标识与 pileNo 一致。
 * 因此无需新增设备映射表；接入多厂商或设备编号不同的桩时，应在此处替换为独立映射关系，
 * 而不应把协议差异扩散到订单和实时状态业务中。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OcppMessageService {

    private static final BigDecimal THOUSAND = BigDecimal.valueOf(1000L);
    private static final int RESPONSE_CACHE_LIMIT = 500;

    private final OcppProperties properties;
    private final OcppMessageCodec codec;
    private final OcppSessionRegistry sessionRegistry;
    private final OcppCommandTracker commandTracker;
    private final OcppMeterBaselineRegistry meterBaselineRegistry;
    private final DistChargingPileMapper pileMapper;
    private final DistChargingPileRealtimeMapper realtimeMapper;
    private final DistChargingOrderMapper orderMapper;
    private final DistChargingOrderSnapshotService snapshotService;
    private final IDistChargingStationService stationService;
    private final Map<String, Map<String, String>> responseCacheByChargePoint = new ConcurrentHashMap<>();

    /**
     * 在握手成功后确认设备标识确实存在于业务桩表，再登记在线会话。
     * 未登记的设备不能仅凭知道 WebSocket 地址就向平台写入任意状态。
     */
    public boolean registerSession(String chargePointId, WebSocketSession session) {
        if (findPileByChargePointId(chargePointId) == null) {
            log.warn("拒绝未登记的 OCPP 设备连接，chargePointId={}", chargePointId);
            return false;
        }
        sessionRegistry.register(chargePointId, session);
        return true;
    }

    public void unregisterSession(String chargePointId, String sessionId) {
        if (sessionRegistry.unregister(chargePointId, sessionId)) {
            // 新连接可能已经替换旧连接；旧连接的关闭回调不能清除新连接刚生成的幂等响应缓存。
            responseCacheByChargePoint.remove(chargePointId);
        }
    }

    /**
     * 通过会话注册表发送协议响应，确保与后台线程下发的远程命令共用串行化会话包装器。
     */
    public void sendResponse(String chargePointId, String response) {
        sessionRegistry.send(chargePointId, response);
    }

    /**
     * 处理桩端发来的任意 OCPP 1.6J 帧。
     *
     * <p>只有 CALL 需要返回协议响应；CALLRESULT 和 CALLERROR 仅完成平台远控命令的关联，
     * 返回 {@code null} 表示 WebSocket 层不得再次向桩端回包。</p>
     */
    public String handleMessage(String chargePointId, String rawMessage) {
        int messageType;
        try {
            messageType = codec.parseMessageType(rawMessage);
        } catch (OcppProtocolException exception) {
            return codec.callError(null, exception.getErrorCode(), exception.getMessage());
        }
        if (messageType == 3) {
            OcppCallResult result = codec.parseCallResult(rawMessage);
            commandTracker.completeResult(chargePointId, result);
            return null;
        }
        if (messageType == 4) {
            OcppCallError error = codec.parseCallError(rawMessage);
            commandTracker.completeError(chargePointId, error);
            return null;
        }
        return handleCall(chargePointId, rawMessage);
    }

    /** 保留为业务测试和内部适配器使用的 CALL 入口。 */
    public String handleCall(String chargePointId, String rawMessage) {
        OcppCall call = null;
        try {
            call = codec.parseCall(rawMessage);
            String cachedResponse = responseCacheByChargePoint
                .computeIfAbsent(chargePointId, ignored -> new ConcurrentHashMap<>())
                .get(call.uniqueId());
            if (cachedResponse != null) {
                // OCPP 重传必须复用 uniqueId；直接重放原响应，避免重复写入状态或订单快照。
                return cachedResponse;
            }
            ObjectNode response = switch (call.action()) {
                case "BootNotification" -> handleBootNotification(chargePointId);
                case "Heartbeat" -> handleHeartbeat(chargePointId);
                case "Authorize" -> handleAuthorize(chargePointId, call.payload());
                case "StatusNotification" -> handleStatusNotification(chargePointId, call.payload());
                case "MeterValues" -> handleMeterValues(chargePointId, call.payload());
                case "StartTransaction" -> handleStartTransaction(chargePointId, call.payload());
                case "StopTransaction" -> handleStopTransaction(chargePointId, call.payload());
                default -> throw new OcppProtocolException("NotSupported", "当前平台暂不支持 OCPP 动作: " + call.action());
            };
            return cacheResponse(chargePointId, call.uniqueId(), codec.callResult(call.uniqueId(), response));
        } catch (OcppProtocolException exception) {
            return cacheResponse(chargePointId, call == null ? null : call.uniqueId(),
                codec.callError(call == null ? null : call.uniqueId(), exception.getErrorCode(), exception.getMessage()));
        } catch (ServiceException exception) {
            return cacheResponse(chargePointId, call == null ? null : call.uniqueId(),
                codec.callError(call == null ? null : call.uniqueId(), "PropertyConstraintViolation", exception.getMessage()));
        } catch (RuntimeException exception) {
            log.error("处理 OCPP 报文失败，chargePointId={}, action={}", chargePointId,
                call == null ? null : call.action(), exception);
            return cacheResponse(chargePointId, call == null ? null : call.uniqueId(),
                codec.callError(call == null ? null : call.uniqueId(), "InternalError", "平台处理 OCPP 报文失败"));
        }
    }

    private ObjectNode handleBootNotification(String chargePointId) {
        DistChargingPile pile = requirePile(chargePointId);
        touchRealtime(pile.getId());
        ObjectNode response = codec.objectNode();
        response.put("status", "Accepted");
        response.put("currentTime", Instant.now().toString());
        response.put("interval", properties.getHeartbeatIntervalSeconds());
        return response;
    }

    private ObjectNode handleHeartbeat(String chargePointId) {
        touchRealtime(requirePile(chargePointId).getId());
        ObjectNode response = codec.objectNode();
        response.put("currentTime", Instant.now().toString());
        return response;
    }

    /**
     * 当前业务订单不保存物理刷卡标签，不能仅凭 idTag 决定是否允许交易。
     * 因此先校验桩端报文完整性，再以该桩是否存在充电中的业务订单作为授权依据；
     * StartTransaction 会继续校验订单归属并复用订单主键作为 transactionId。
     */
    private ObjectNode handleAuthorize(String chargePointId, JsonNode payload) {
        DistChargingPile pile = requirePile(chargePointId);
        requiredText(payload, "idTag");

        ObjectNode response = codec.objectNode();
        response.putObject("idTagInfo")
            .put("status", findChargingOrder(pile.getId()) == null ? "Invalid" : "Accepted");
        return response;
    }

    private ObjectNode handleStatusNotification(String chargePointId, JsonNode payload) {
        DistChargingPile pile = requirePile(chargePointId);
        int connectorId = requiredPositiveInt(payload, "connectorId", true);
        String status = requiredText(payload, "status");

        /*
         * 当前业务模型是一桩一枪。connectorId=0 表示整桩状态，1 表示唯一枪口；
         * 多枪桩先正常应答，避免因暂未建枪口模型断开设备，但不覆盖该业务桩的主状态。
         */
        if (connectorId <= 1) {
            updatePileStatus(pile, toPileStatus(status));
        }
        touchRealtime(pile.getId());
        return codec.objectNode();
    }

    private ObjectNode handleMeterValues(String chargePointId, JsonNode payload) {
        DistChargingPile pile = requirePile(chargePointId);
        int connectorId = requiredPositiveInt(payload, "connectorId", false);
        if (connectorId > 1) {
            throw new OcppProtocolException("PropertyConstraintViolation", "当前业务仅支持 connectorId=1 的 MeterValues");
        }
        OcppTelemetry telemetry = parseTelemetry(payload);
        validateTelemetry(pile, telemetry);
        DistChargingOrder order = telemetry.absoluteEnergyKwh() == null ? null : findChargingOrder(pile.getId());
        if (order != null) {
            // 在写入实时表前先完成订单归属校验，避免错误 transactionId 连设备状态也一并污染。
            validateOrderTimestamp(order, telemetry.recordTime());
            validateMeterTransaction(payload, order);
        }
        updateRealtime(pile.getId(), telemetry);

        if (order != null) {
            recordOrderSnapshot(order, telemetry, telemetry.absoluteEnergyKwh());
        }
        return codec.objectNode();
    }

    private ObjectNode handleStartTransaction(String chargePointId, JsonNode payload) {
        DistChargingPile pile = requirePile(chargePointId);
        int connectorId = requiredPositiveInt(payload, "connectorId", false);
        ObjectNode response = codec.objectNode();
        if (connectorId > 1) {
            response.putObject("idTagInfo").put("status", "Invalid");
            return response;
        }

        DistChargingOrder order = findChargingOrder(pile.getId());
        if (order == null) {
            // 本系统当前只接受由业务订单发起的交易，防止未知刷卡交易进入错误订单。
            response.putObject("idTagInfo").put("status", "Invalid");
            return response;
        }

        BigDecimal meterStartKwh = whToKwh(requiredNonNegativeDecimal(payload, "meterStart"));
        LocalDateTime recordTime = requiredTimestamp(payload, "timestamp");
        validateTimestamp(recordTime);
        meterBaselineRegistry.rememberStart(order.getId(), meterStartKwh);
        recordInitialSnapshot(order, recordTime);

        // 复用业务订单主键作为 OCPP transactionId，保证 StopTransaction 可稳定回查订单。
        response.put("transactionId", order.getId());
        response.putObject("idTagInfo").put("status", "Accepted");
        return response;
    }

    private ObjectNode handleStopTransaction(String chargePointId, JsonNode payload) {
        DistChargingPile pile = requirePile(chargePointId);
        long transactionId = requiredDecimal(payload, "transactionId").longValueExact();
        DistChargingOrder order = orderMapper.selectById(transactionId);
        if (order == null || order.getOrderStatus() != OrderStatus.CHARGING
            || !pile.getId().equals(order.getPileId())) {
            throw new OcppProtocolException("PropertyConstraintViolation", "StopTransaction 未匹配到充电中的业务订单");
        }

        BigDecimal meterStopKwh = whToKwh(requiredNonNegativeDecimal(payload, "meterStop"));
        LocalDateTime recordTime = requiredTimestamp(payload, "timestamp");
        validateOrderTimestamp(order, recordTime);
        recordOrderSnapshot(order, new OcppTelemetry(recordTime, null, null, null, null, null, meterStopKwh), meterStopKwh);
        meterBaselineRegistry.forget(order.getId());
        return codec.objectNode();
    }

    private void updatePileStatus(DistChargingPile pile, PileStatus nextStatus) {
        if (pile.getStatus() == nextStatus) {
            return;
        }
        pile.setStatus(nextStatus);
        pileMapper.updateById(pile);
        stationService.refreshPileStats(pile.getStationId());
    }

    private void updateRealtime(Long pileId, OcppTelemetry telemetry) {
        DistChargingPileRealtime realtime = realtimeMapper.selectByPileId(pileId);
        boolean created = realtime == null;
        if (created) {
            realtime = new DistChargingPileRealtime();
            realtime.setPileId(pileId);
        }
        if (telemetry.voltage() != null) {
            realtime.setVoltage(telemetry.voltage());
        }
        if (telemetry.currentA() != null) {
            realtime.setCurrentA(telemetry.currentA());
        }
        if (telemetry.powerKw() != null) {
            realtime.setPowerKw(telemetry.powerKw());
        }
        if (telemetry.interfaceTemp() != null) {
            realtime.setInterfaceTemp(telemetry.interfaceTemp());
        }
        realtime.setUpdateTime(telemetry.recordTime());
        if (created) {
            realtimeMapper.insert(realtime);
        } else {
            realtimeMapper.updateById(realtime);
        }
    }

    private void touchRealtime(Long pileId) {
        updateRealtime(pileId, new OcppTelemetry(LocalDateTime.now(), null, null, null, null, null, null));
    }

    private void recordOrderSnapshot(DistChargingOrder order, OcppTelemetry telemetry, BigDecimal absoluteEnergyKwh) {
        DistChargingOrderSnapshot latest = snapshotService.getOne(new LambdaQueryWrapper<DistChargingOrderSnapshot>()
            .eq(DistChargingOrderSnapshot::getOrderId, order.getId())
            .eq(DistChargingOrderSnapshot::getPileId, order.getPileId())
            .orderByDesc(DistChargingOrderSnapshot::getRecordTime)
            .last("LIMIT 1"), false);
        BigDecimal latestConsumption = latest == null ? null : latest.getElectricityKwh();
        BigDecimal consumption = meterBaselineRegistry.resolveConsumption(order.getId(), absoluteEnergyKwh, latestConsumption);
        if (latest != null && telemetry.recordTime().equals(latest.getRecordTime())
            && latest.getElectricityKwh() != null && consumption.compareTo(latest.getElectricityKwh()) == 0) {
            return;
        }
        recordSnapshot(order, telemetry.recordTime(), telemetry.voltage(), telemetry.currentA(), telemetry.powerKw(),
            telemetry.soc(), consumption);
    }

    private void recordInitialSnapshot(DistChargingOrder order, LocalDateTime recordTime) {
        DistChargingOrderSnapshot existing = snapshotService.getOne(new LambdaQueryWrapper<DistChargingOrderSnapshot>()
            .eq(DistChargingOrderSnapshot::getOrderId, order.getId())
            .eq(DistChargingOrderSnapshot::getPileId, order.getPileId())
            .eq(DistChargingOrderSnapshot::getRecordTime, recordTime)
            .last("LIMIT 1"), false);
        if (existing == null) {
            recordSnapshot(order, recordTime, null, null, null, null, BigDecimal.ZERO);
        }
    }

    private void recordSnapshot(DistChargingOrder order, LocalDateTime recordTime, BigDecimal voltage,
                                BigDecimal currentA, BigDecimal powerKw, Integer soc, BigDecimal electricityKwh) {
        DistChargingOrderSnapshot snapshot = new DistChargingOrderSnapshot();
        snapshot.setOrderId(order.getId());
        snapshot.setPileId(order.getPileId());
        snapshot.setVoltage(voltage);
        snapshot.setCurrentA(currentA);
        snapshot.setPowerKw(powerKw);
        snapshot.setSoc(soc);
        snapshot.setElectricityKwh(electricityKwh);
        snapshot.setRecordTime(recordTime);
        snapshotService.recordDeviceSnapshot(snapshot);
    }

    private OcppTelemetry parseTelemetry(JsonNode payload) {
        JsonNode meterValues = payload.path("meterValue");
        if (!meterValues.isArray() || meterValues.isEmpty()) {
            throw new OcppProtocolException("PropertyConstraintViolation", "MeterValues 缺少 meterValue 数组");
        }
        JsonNode latest = meterValues.get(meterValues.size() - 1);
        LocalDateTime recordTime = requiredTimestamp(latest, "timestamp");
        JsonNode sampledValues = latest.path("sampledValue");
        if (!sampledValues.isArray() || sampledValues.isEmpty()) {
            throw new OcppProtocolException("PropertyConstraintViolation", "MeterValues 缺少 sampledValue 数组");
        }

        BigDecimal voltage = null;
        BigDecimal currentA = null;
        BigDecimal powerKw = null;
        BigDecimal interfaceTemp = null;
        BigDecimal absoluteEnergyKwh = null;
        Integer soc = null;
        for (JsonNode sampledValue : sampledValues) {
            String measurand = sampledValue.path("measurand").asText("Energy.Active.Import.Register");
            BigDecimal value = requiredDecimal(sampledValue, "value");
            String unit = sampledValue.path("unit").asText();
            switch (measurand) {
                case "Voltage" -> voltage = value;
                case "Current.Import" -> currentA = value;
                case "Power.Active.Import" -> powerKw = normalizePower(value, unit);
                case "Temperature" -> interfaceTemp = value;
                case "Energy.Active.Import.Register" -> absoluteEnergyKwh = normalizeEnergy(value, unit);
                case "SoC" -> soc = validateSoc(value);
                default -> {
                    // OCPP 允许上报扩展 measurand；一期不识别时忽略，不能影响核心遥测入库。
                }
            }
        }
        return new OcppTelemetry(recordTime, voltage, currentA, powerKw, interfaceTemp, soc, absoluteEnergyKwh);
    }

    /**
     * 校验单枪设备可提供的常规电参边界。上限优先使用桩档案额定值并保留 20% 测量误差，
     * 档案缺失时采用足以拦截明显异常值的保守绝对上限。
     */
    private void validateTelemetry(DistChargingPile pile, OcppTelemetry telemetry) {
        validateTimestamp(telemetry.recordTime());
        validateRange("Voltage", telemetry.voltage(), BigDecimal.ZERO,
            upperBound(pile.getVoltageMax(), new BigDecimal("1200")));
        validateRange("Current.Import", telemetry.currentA(), BigDecimal.ZERO,
            upperBound(pile.getCurrentMax(), new BigDecimal("1000")));
        validateRange("Power.Active.Import", telemetry.powerKw(), BigDecimal.ZERO,
            upperBound(pile.getPowerKw(), new BigDecimal("1000")));
        validateRange("Temperature", telemetry.interfaceTemp(), new BigDecimal("-50"), new BigDecimal("150"));
        validateRange("Energy.Active.Import.Register", telemetry.absoluteEnergyKwh(), BigDecimal.ZERO, null);
    }

    private BigDecimal upperBound(BigDecimal ratedValue, BigDecimal fallback) {
        return ratedValue == null || ratedValue.signum() <= 0
            ? fallback : ratedValue.multiply(new BigDecimal("1.20"));
    }

    private void validateRange(String field, BigDecimal value, BigDecimal minimum, BigDecimal maximum) {
        if (value == null) {
            return;
        }
        if (minimum != null && value.compareTo(minimum) < 0 || maximum != null && value.compareTo(maximum) > 0) {
            throw new OcppProtocolException("PropertyConstraintViolation", field + " 超出允许范围");
        }
    }

    private void validateMeterTransaction(JsonNode payload, DistChargingOrder order) {
        Long transactionId = optionalPositiveLong(payload, "transactionId");
        if (transactionId == null) {
            if (!properties.isAllowMeterValuesWithoutTransactionId()) {
                throw new OcppProtocolException("PropertyConstraintViolation",
                    "充电中的 MeterValues 必须携带与订单一致的 transactionId");
            }
            return;
        }
        if (!order.getId().equals(transactionId)) {
            throw new OcppProtocolException("PropertyConstraintViolation", "MeterValues transactionId 与当前订单不一致");
        }
    }

    private void validateOrderTimestamp(DistChargingOrder order, LocalDateTime recordTime) {
        validateTimestamp(recordTime);
        if (order.getStartTime() != null && recordTime.isBefore(order.getStartTime().minusSeconds(properties.getMaximumClockSkewSeconds()))) {
            throw new OcppProtocolException("PropertyConstraintViolation", "设备上报时间早于当前订单开始时间");
        }
    }

    private void validateTimestamp(LocalDateTime recordTime) {
        if (recordTime.isAfter(LocalDateTime.now().plusSeconds(properties.getMaximumClockSkewSeconds()))) {
            throw new OcppProtocolException("PropertyConstraintViolation", "设备上报时间超过平台允许的未来偏差");
        }
    }

    private DistChargingPile requirePile(String chargePointId) {
        DistChargingPile pile = findPileByChargePointId(chargePointId);
        if (pile == null) {
            throw new OcppProtocolException("SecurityError", "充电桩未登记或 chargePointId 不唯一");
        }
        return pile;
    }

    private DistChargingPile findPileByChargePointId(String chargePointId) {
        if (StringUtils.isBlank(chargePointId)) {
            return null;
        }
        List<DistChargingPile> piles = pileMapper.selectList(new LambdaQueryWrapper<DistChargingPile>()
            .eq(DistChargingPile::getPileNo, chargePointId));
        return piles.size() == 1 ? piles.get(0) : null;
    }

    private DistChargingOrder findChargingOrder(Long pileId) {
        List<DistChargingOrder> orders = orderMapper.selectList(new LambdaQueryWrapper<DistChargingOrder>()
            .eq(DistChargingOrder::getPileId, pileId)
            .eq(DistChargingOrder::getOrderStatus, OrderStatus.CHARGING)
            .orderByDesc(DistChargingOrder::getStartTime));
        if (orders.size() > 1) {
            throw new ServiceException("同一充电桩存在多个充电中订单，拒绝写入 OCPP 计费快照");
        }
        return orders.isEmpty() ? null : orders.get(0);
    }

    private PileStatus toPileStatus(String status) {
        return switch (status.toUpperCase(Locale.ROOT)) {
            case "AVAILABLE" -> PileStatus.AVAILABLE;
            case "FAULTED" -> PileStatus.FAULT;
            case "UNAVAILABLE" -> PileStatus.MAINTENANCE;
            case "PREPARING", "CHARGING", "SUSPENDEDEV", "SUSPENDEDEVSE", "FINISHING", "RESERVED" -> PileStatus.OCCUPIED;
            default -> throw new OcppProtocolException("PropertyConstraintViolation", "未知的 OCPP 充电桩状态: " + status);
        };
    }

    private BigDecimal normalizePower(BigDecimal value, String unit) {
        return "KW".equalsIgnoreCase(unit) ? value : value.divide(THOUSAND, 3, RoundingMode.HALF_UP);
    }

    private BigDecimal normalizeEnergy(BigDecimal value, String unit) {
        return "KWH".equalsIgnoreCase(unit) ? value : value.divide(THOUSAND, 3, RoundingMode.HALF_UP);
    }

    private BigDecimal whToKwh(BigDecimal value) {
        return value.divide(THOUSAND, 3, RoundingMode.HALF_UP);
    }

    private Integer validateSoc(BigDecimal value) {
        int soc;
        try {
            soc = value.intValueExact();
        } catch (ArithmeticException exception) {
            throw new OcppProtocolException("PropertyConstraintViolation", "SoC 必须是 0 到 100 的整数");
        }
        if (soc < 0 || soc > 100) {
            throw new OcppProtocolException("PropertyConstraintViolation", "SoC 必须在 0 到 100 之间");
        }
        return soc;
    }

    private int requiredPositiveInt(JsonNode payload, String field, boolean zeroAllowed) {
        BigDecimal value = requiredDecimal(payload, field);
        try {
            int number = value.intValueExact();
            if (number < 0 || (!zeroAllowed && number == 0)) {
                throw new ArithmeticException();
            }
            return number;
        } catch (ArithmeticException exception) {
            throw new OcppProtocolException("PropertyConstraintViolation", field + " 必须是有效的非负整数");
        }
    }

    private String requiredText(JsonNode payload, String field) {
        JsonNode value = payload.get(field);
        if (value == null || !value.isTextual() || StringUtils.isBlank(value.asText())) {
            throw new OcppProtocolException("PropertyConstraintViolation", field + " 不能为空");
        }
        return value.asText();
    }

    private BigDecimal requiredDecimal(JsonNode payload, String field) {
        JsonNode value = payload.get(field);
        if (value == null || value.isNull() || StringUtils.isBlank(value.asText())) {
            throw new OcppProtocolException("PropertyConstraintViolation", field + " 不能为空");
        }
        try {
            return new BigDecimal(value.asText());
        } catch (NumberFormatException exception) {
            throw new OcppProtocolException("PropertyConstraintViolation", field + " 不是有效数值");
        }
    }

    private BigDecimal requiredNonNegativeDecimal(JsonNode payload, String field) {
        BigDecimal value = requiredDecimal(payload, field);
        if (value.signum() < 0) {
            throw new OcppProtocolException("PropertyConstraintViolation", field + " 不能为负数");
        }
        return value;
    }

    private Long optionalPositiveLong(JsonNode payload, String field) {
        JsonNode value = payload.get(field);
        if (value == null || value.isNull() || StringUtils.isBlank(value.asText())) {
            return null;
        }
        try {
            long number = new BigDecimal(value.asText()).longValueExact();
            if (number <= 0) {
                throw new ArithmeticException();
            }
            return number;
        } catch (ArithmeticException | NumberFormatException exception) {
            throw new OcppProtocolException("PropertyConstraintViolation", field + " 必须是有效的正整数");
        }
    }

    private LocalDateTime requiredTimestamp(JsonNode payload, String field) {
        String timestamp = requiredText(payload, field);
        try {
            return Instant.parse(timestamp).atZone(ZoneId.systemDefault()).toLocalDateTime();
        } catch (DateTimeParseException exception) {
            throw new OcppProtocolException("PropertyConstraintViolation", field + " 必须是 ISO-8601 UTC 时间");
        }
    }

    private String cacheResponse(String chargePointId, String uniqueId, String response) {
        if (uniqueId == null) {
            return response;
        }
        Map<String, String> responseCache = responseCacheByChargePoint
            .computeIfAbsent(chargePointId, ignored -> new ConcurrentHashMap<>());
        if (responseCache.size() >= RESPONSE_CACHE_LIMIT) {
            responseCache.clear();
        }
        responseCache.putIfAbsent(uniqueId, response);
        return response;
    }

    private record OcppTelemetry(LocalDateTime recordTime, BigDecimal voltage, BigDecimal currentA,
                                 BigDecimal powerKw, BigDecimal interfaceTemp, Integer soc,
                                 BigDecimal absoluteEnergyKwh) {
    }
}
