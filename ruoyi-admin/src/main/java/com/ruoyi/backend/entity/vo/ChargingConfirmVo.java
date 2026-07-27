package com.ruoyi.backend.entity.vo;

import lombok.Data;
import com.ruoyi.backend.enums.ChargingBillingMode;

import java.math.BigDecimal;

@Data
public class ChargingConfirmVo {
    /** 两项费用模式一致时的合计单价；混合模式返回 null。 */
    private BigDecimal unitFee;
    /** 计费模式由前端转换为元/度或元/时文案。 */
    private ChargingBillingMode billingMode;
    private ChargingBillingMode electricityFeeBillingMode;
    private ChargingBillingMode serviceFeeBillingMode;
    private Long stationId;
    private Long pileId;
    private String pileNo;
    private Integer status;
    private String statusText;

    private String stationName;        // 站点名
    private String businessHours;      // 营业时间 ← 新增

    /** 两项费用均按度时的合计单价；其他模式返回 null。 */
    private BigDecimal pricePerKwh;
    private BigDecimal currentA;       // 电流
    private BigDecimal voltage;        // 电压
    private BigDecimal powerKw;        // 功率
}
