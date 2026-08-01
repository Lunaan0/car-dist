package com.ruoyi.backend.entity.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

/** App 发起结束充电后的处理结果。 */
@Data
@AllArgsConstructor
public class AppChargingOrderFinishVO {

    /** true 表示订单已完成结算；false 表示已下发停机指令，正在等待桩端终态报文。 */
    private Boolean completed;

    /** OCPP 远程停止指令标识；订单直接完成结算时为空。 */
    private String commandId;
}
