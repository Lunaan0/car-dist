package com.ruoyi.backend.entity.domain;

import java.math.BigDecimal;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import java.time.LocalDateTime;
import java.io.Serializable;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 充电桩实时状态表
 * </p>
 *
 * @author author
 * @since 2026-07-01
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_charging_pile_realtime")
public class DistChargingPileRealtime implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 充电桩ID
     */
    private Long pileId;

    /**
     * 当前电压（V）
     */
    private BigDecimal voltage;

    /**
     * 当前电流（A）
     */
    private BigDecimal currentA;

    /**
     * 当前功率（kW）
     */
    private BigDecimal powerKw;

    /**
     * 接口温度（°C）
     */
    private BigDecimal interfaceTemp;

    /**
     * 累计运行时长（天）
     */
    private Integer runningDays;

    /**
     * 更新时间
     */
    private LocalDateTime updateTime;


}
