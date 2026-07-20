package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * App 发起充电时创建订单的请求参数。
 *
 * <p>订单金额不由 App 传入，必须依据设备终态快照和服务端站点费率结算，
 * 防止客户端篡改订单金额。</p>
 */
@Data
public class ChargingOrderCreateDTO {

    @NotNull(message = "充电站不能为空")
    private Long stationId;

    @NotNull(message = "充电桩不能为空")
    private Long pileId;
}
