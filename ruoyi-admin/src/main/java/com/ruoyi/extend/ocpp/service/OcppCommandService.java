package com.ruoyi.extend.ocpp.service;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ruoyi.backend.entity.domain.DistChargingPile;
import com.ruoyi.backend.mapper.DistChargingPileMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.extend.ocpp.model.OcppMessageCodec;
import com.ruoyi.extend.ocpp.model.OcppCommandResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;
import java.util.Optional;

/**
 * 最小 OCPP 远程控制下发服务。
 *
 * <p>本类只负责向当前在线会话发送协议 CALL，并将唯一标识返回给调用方。OCPP 的执行结果
 * 由设备后续的 CALLRESULT、StatusNotification 和交易报文共同确认，不能以发送成功替代充电成功。</p>
 */
@Service
@RequiredArgsConstructor
public class OcppCommandService {

    private final OcppMessageCodec codec;
    private final OcppSessionRegistry sessionRegistry;
    private final DistChargingPileMapper pileMapper;
    private final OcppCommandTracker commandTracker;

    public String remoteStart(Long pileId, String idTag) {
        if (StringUtils.isBlank(idTag)) {
            throw new ServiceException("OCPP 启动充电指令必须提供 idTag");
        }
        DistChargingPile pile = requirePile(pileId);
        ObjectNode payload = codec.objectNode();
        payload.put("connectorId", 1);
        payload.put("idTag", idTag);
        return send(pile.getOcppChargePointId(), "RemoteStartTransaction", payload);
    }

    public String remoteStop(Long pileId, Long transactionId) {
        if (transactionId == null || transactionId <= 0) {
            throw new ServiceException("OCPP 停止充电指令必须提供有效 transactionId");
        }
        DistChargingPile pile = requirePile(pileId);
        ObjectNode payload = codec.objectNode();
        payload.put("transactionId", transactionId);
        return send(pile.getOcppChargePointId(), "RemoteStopTransaction", payload);
    }

    /**
     * 查询当前实例内的协议回执状态。
     *
     * <p>PENDING 只表示报文已写入 WebSocket 会话，不能代表桩端已经执行充电或停止动作。</p>
     */
    public Optional<OcppCommandResult> getCommandResult(String uniqueId) {
        return commandTracker.get(uniqueId);
    }

    private String send(String chargePointId, String action, ObjectNode payload) {
        String uniqueId = UUID.randomUUID().toString();
        commandTracker.register(uniqueId, chargePointId, action);
        try {
            sessionRegistry.send(chargePointId, codec.call(uniqueId, action, payload));
        } catch (RuntimeException exception) {
            commandTracker.remove(uniqueId);
            throw exception;
        }
        return uniqueId;
    }

    private DistChargingPile requirePile(Long pileId) {
        if (pileId == null) {
            throw new ServiceException("充电桩 ID 不能为空");
        }
        DistChargingPile pile = pileMapper.selectById(pileId);
        if (pile == null || StringUtils.isBlank(pile.getOcppChargePointId())) {
            throw new ServiceException("充电桩不存在或未配置 OCPP chargePointId");
        }
        return pile;
    }
}
