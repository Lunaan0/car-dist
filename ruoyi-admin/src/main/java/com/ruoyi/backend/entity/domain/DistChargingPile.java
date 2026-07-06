package com.ruoyi.backend.entity.domain;

import java.math.BigDecimal;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import java.time.LocalDateTime;
import java.io.Serializable;

import com.ruoyi.backend.enums.ChargeType;
import com.ruoyi.backend.enums.ChargingInterfaceType;
import com.ruoyi.backend.enums.CurrentType;
import com.ruoyi.backend.enums.PileStatus;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 充电桩表
 * </p>
 *
 * @author author
 * @since 2026-07-01
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_charging_pile")
public class DistChargingPile extends BaseEntity {


    /**
     * 充电桩ID
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 所属充电站ID
     */
    private Long stationId;

    /**
     * 桩编号，如：A1、B1、01
     */
    private String pileNo;

    /**
     * 桩展示名称
     */
    private String pileName;

    /**
     * 充电类型：0快充 1慢充
     */
    private ChargeType chargeType;

    /**
     * 电流类型：0直流 1交流
     */
    private CurrentType currentType;

    /**
     * 额定功率（kW），如120.0
     */
    private BigDecimal powerKw;

    /**
     * 接口标准，如：CCS、国标GB/T
     */
    private ChargingInterfaceType interfaceType;

    /**
     * 最小输出电压（V）
     */
    private BigDecimal voltageMin;

    /**
     * 最大输出电压（V）
     */
    private BigDecimal voltageMax;

    /**
     * 最大输出电流（A）
     */
    private BigDecimal currentMax;

    /**
     * 状态：0可用 1占用 2故障 3维修中
     */
    private PileStatus status;

    /**
     * 排序
     */
    private Integer sortOrder;
}
