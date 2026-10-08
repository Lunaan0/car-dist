package com.ruoyi.server.entity.domain;

import com.baomidou.mybatisplus.annotation.*;


import com.ruoyi.server.enums.DriveType;
import com.ruoyi.server.enums.EnergyType;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 车型配置版本
 * </p>
 *
 * @author author
 * @since 2026-06-30
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("car_variant")
public class CarVariant extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 关联车型
     */
    private Long modelId;

    /**
     * 配置名称，如 智驾Pro版
     */
    private String name;

    /** 版本专属展示图片对象键；为空时 App 使用所属车型封面图。 */
    private String imagePath;

    /** 版本展示图未裁剪原图，仅供管理端重新裁剪；为空时不覆盖车型封面原图。 */
    private String originalImagePath;

    /**
     * 官方售价（单位：分）
     */
    private Long priceCents;

    /** 以下成本用于新订单快照，调整不会追溯已下单订单。 */
    private Long vehicleCostCents;
    private Long licenseCostCents;
    private Long gpsCostCents;
    private Long customerServiceCostCents;
    private Long insuranceCostCents;

    /**
     * 续航（km）
     */
    private Integer rangeKm;
    /**
     * 驱动类型: 0-前置前驱 1-前置后驱 2-全时四驱 3-分时四驱
     */
    private DriveType driveType;
    /**
     *  动力类型: 0-纯燃油 1-纯电动 2-插电混动 3-油电混动 4-增程式 5-氢燃料电池
     */
    private EnergyType energyType;

    /**
     * 座位数
     */
    private Integer seats;

    /**
     * 特性列表，如 ["L2智驾", "8155芯片"]
     */
    private String features;

    /**
     * 整车结构化参数 JSON。仅保存版本固有的可展示参数，例如车身尺寸、轴距、整备质量、
     * 功率、扭矩、电池容量、充电时间和能耗；价格、库存和套餐仍使用各自独立业务字段。
     */
    private String specificationsJson;

    /**
     * 是否默认展示
     */
    private Boolean isDefault;

    /**
     * 整车质量保证年限；0 表示当前版本不提供整车质保。
     * 下单时会复制到订单车辆档案，后续调整不追溯影响历史订单。
     */
    private Integer warrantyYears;

    /**
     * 整车质量保证范围；年限大于 0 时必须填写。
     */
    private String warrantyScope;
}
