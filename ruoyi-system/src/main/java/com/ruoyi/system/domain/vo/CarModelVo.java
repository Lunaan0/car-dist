package com.ruoyi.system.domain.vo;

import com.ruoyi.system.enums.CarCategory;
import lombok.Data;

import java.util.List;

/**
 * 车型 VO (用于小程序/H5 车型列表 & 详情展示)
 *
 * @author Liuwl
 * @since 2026/6/30
 */
@Data
public class CarModelVo {

    // ==================== 车型基本信息 ====================

    /** 车型ID */
    private Long id;

    /** 车型编码，如 XRS7 */
    private String code;

    /** 车型名称，如 星润 S7 */
    private String name;

    /** 车辆图片路径 */
    private String imagePath;

    /** 品牌，如 星润 */
    private String brand;

    /** 车型类别 */
    private CarCategory category;

    /** 简介 */
    private String description;

    /** 是否上架 */
    private Boolean isActive;

    /** 排序权重 */
    private Integer sortOrder;

    // ==================== 聚合字段（价格来自 CarVariant） ====================

    /** 最低价格（单位：分），取自所有版本的 min price */
    private Long minPriceCents;

    /** 最高价格（单位：分），取自所有版本的 max price */
    private Long maxPriceCents;

    /** 配置版本数量 */
    private Integer variantCount;
}
