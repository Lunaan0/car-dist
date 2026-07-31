package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 充电桩实时数据视图，不返回实时表内部主键。 */
@Data
public class ChargingPileRealtimeVO {
    private Long pileId;
    private BigDecimal voltage;
    private BigDecimal currentA;
    private BigDecimal powerKw;
    private BigDecimal interfaceTemp;
    private Integer runningDays;
    private LocalDateTime updateTime;
}
