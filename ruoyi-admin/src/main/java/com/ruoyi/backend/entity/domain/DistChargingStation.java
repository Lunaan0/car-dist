package com.ruoyi.backend.entity.domain;

import java.math.BigDecimal;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;

import com.ruoyi.backend.enums.ChargingOperatorType;
import com.ruoyi.backend.enums.ChargingBillingMode;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 充电站表
 * </p>
 *
 * @author author
 * @since 2026-07-01
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_charging_station")
public class DistChargingStation extends BaseEntity {


    /**
     * 充电站ID
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 站点名称，如：开迈斯超充站
     */
    private String stationName;

    /**
     * 站点编号，如：CP-20231205-001
     */
    private String stationCode;

    /**
     * 运营类型：0自营 1加盟 2第三方
     */
    private ChargingOperatorType operatorType;

    /**
     * 省
     */
    private String province;

    /**
     * 市
     */
    private String city;

    /**
     * 区/县
     */
    private String district;

    /**
     * 详细地址
     */
    private String address;

    /**
     * 经度
     */
    private BigDecimal longitude;

    /**
     * 纬度
     */
    private BigDecimal latitude;

    /**
     * 营业时间
     */
    private String businessHours;

    /**
     * 站点图片
     */
    private String imageUrl;

    /**
     * 评分，如4.8
     */
    private BigDecimal rating;

    /**
     * 总桩数
     */
    private Integer totalPiles;

    /**
     * 可用桩数
     */
    private Integer availablePiles;

    /**
     * 电费和服务费共用的计费模式。
     *
     * <p>按时模式仅改变这两个价格字段的单位为元/时；停车费始终单独按元/时处理。</p>
     */
    private ChargingBillingMode billingMode;

    /** 电费计费方式。新站点必须独立配置；为空时兼容旧字段 billingMode。 */
    private ChargingBillingMode electricityFeeBillingMode;

    /** 服务费计费方式。新站点必须独立配置；为空时兼容旧字段 billingMode。 */
    private ChargingBillingMode serviceFeeBillingMode;

    /**
     * 服务费（元/度）
     */
    private BigDecimal serviceFee;

    /**
     * 电费（元/度）
     */
    private BigDecimal electricityFee;

    /**
     * 停车费（元/小时）
     */
    private BigDecimal parkingFee;

    /** 电费直接成本单价，单位元，按站点计费模式解释。 */
    @JsonIgnore
    private BigDecimal electricityCost;
    /** 服务费直接成本单价，单位元，按站点计费模式解释。 */
    @JsonIgnore
    private BigDecimal serviceCost;
    /** 停车费直接成本单价，单位元/小时。 */
    @JsonIgnore
    private BigDecimal parkingCost;

    /**
     * 标签，如：超快充,免停车费
     */
    private String tags;

    /**
     * 状态：0正常 1停用
     */
    private String status;
}
