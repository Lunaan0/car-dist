package com.ruoyi.backend.entity.vo;

import com.ruoyi.backend.enums.CarCategory;
import com.ruoyi.backend.enums.CarStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "App 车型列表项")
public class CarModelVo {

    @Schema(description = "车型 ID", example = "1")
    private Long id;

    @Schema(description = "车型编码", example = "MODEL-A")
    private String code;

    @Schema(description = "车型名称", example = "灵创 A01")
    private String name;

    @Schema(description = "车辆图片地址")
    private String imagePath;

    @Schema(description = "品牌名称", example = "灵创汽车")
    private String brand;

    @Schema(description = "车型类别")
    private CarCategory category;

    @Schema(description = "车型简介")
    private String description;

    @Schema(description = "车型状态")
    private CarStatus status;

    @Schema(description = "是否上架", example = "true")
    private Boolean isActive;

    @Schema(description = "排序权重", example = "10")
    private Integer sortOrder;

    @Schema(description = "最低价格，单位分", example = "15980000")
    private Long minPriceCents;

    @Schema(description = "最高价格，单位分", example = "22980000")
    private Long maxPriceCents;

    @Schema(description = "配置版本数量", example = "3")
    private Integer variantCount;

    @Schema(description = "最低价格口径的月供，单位分", example = "328000")
    private Long minMonthlyPaymentCents;

    @Schema(description = "卡片展示版本 ID", example = "10")
    private Long displayVariantId;

    @Schema(description = "卡片展示版本名称", example = "智驾 Pro 版")
    private String displayVariantName;

    @Schema(description = "卡片展示版本续航，单位 km", example = "620")
    private Integer displayRangeKm;

    @Schema(description = "卡片展示版本座位数", example = "5")
    private Integer displaySeats;

    @Schema(description = "卡片展示版本驱动形式", example = "后驱")
    private String displayDriveType;

    @Schema(description = "卡片展示版本价格，单位分", example = "18980000")
    private Long displayPriceCents;

    @Schema(description = "卡片展示版本月供，单位分", example = "328000")
    private Long displayMonthlyPaymentCents;

    @Schema(description = "价格展示文案", example = "18.98万起")
    private String priceText;

    @Schema(description = "月供展示文案", example = "月付3280")
    private String monthlyPaymentText;

    @Schema(description = "车型状态展示文案", example = "新车")
    private String statusText;

    @Schema(description = "卡片规格摘要", example = "620km · 后驱 · 智驾 Pro 版")
    private String specSummary;
}
