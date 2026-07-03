package com.ruoyi.backend.entity.vo;

import com.ruoyi.backend.enums.CarCategory;
import com.ruoyi.backend.enums.CarStatus;
import lombok.Data;

/**
 * 车型列表/详情展示 VO
 *
 * @author Liuwl
 * @since 2026/6/30
 */
@Data
public class CarModelVo {

    /** 车型ID */
    private Long id;

    /** 车型编码 */
    private String code;

    /** 车型名称 */
    private String name;

    /** 车辆图片路径 */
    private String imagePath;

    /** 品牌 */
    private String brand;

    /** 车型类别 */
    private CarCategory category;

    /** 简介 */
    private String description;

    /** 车型状态：新车/二手车/以租代购 */
    private CarStatus status;

    /** 是否上架 */
    private Boolean isActive;

    /** 排序权重 */
    private Integer sortOrder;

    /** 最低价格（分） */
    private Long minPriceCents;

    /** 最高价格（分） */
    private Long maxPriceCents;

    /** 配置版本数量 */
    private Integer variantCount;

    /** 最低价口径的月供（分） */
    private Long minMonthlyPaymentCents;

    /** 卡片展示版本ID */
    private Long displayVariantId;

    /** 卡片展示版本名称 */
    private String displayVariantName;

    /** 卡片展示版本续航 */
    private Integer displayRangeKm;

    /** 卡片展示版本座位数 */
    private Integer displaySeats;

    /** 卡片展示版本驱动形式 */
    private String displayDriveType;

    /** 卡片展示版本价格（分） */
    private Long displayPriceCents;

    /** 卡片展示版本月供（分） */
    private Long displayMonthlyPaymentCents;

    /** 价格展示文案，例如 18.98万起 */
    private String priceText;

    /** 月供展示文案，例如 月付3280 */
    private String monthlyPaymentText;

    /** 车型状态展示文案 */
    private String statusText;

    /** 卡片规格摘要 */
    private String specSummary;
}
