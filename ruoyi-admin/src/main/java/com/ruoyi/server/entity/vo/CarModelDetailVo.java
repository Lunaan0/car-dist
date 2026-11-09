package com.ruoyi.server.entity.vo;

import com.ruoyi.server.enums.CarCategory;
import com.ruoyi.server.enums.CarStatus;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "App 车型详情")
public class CarModelDetailVo {

    @Schema(description = "车型 ID", example = "1")
    private Long id;

    @Schema(description = "车型编码", example = "MODEL-A")
    private String code;

    @Schema(description = "车型名称", example = "灵创 A01")
    private String name;

    @Schema(description = "车辆图片地址")
    private String imagePath;

    @ArraySchema(schema = @Schema(description = "详情图对象键，App 端需经 presign 解析后展示", example = "car-model/detail/2026/11/09/abc.jpg"))
    private List<String> detailImages;

    @Schema(description = "品牌名称", example = "灵创汽车")
    private String brand;

    @Schema(description = "车型类别")
    private CarCategory category;

    @Schema(description = "车型状态")
    private CarStatus status;

    @Schema(description = "车型状态展示文案", example = "新车")
    private String statusText;

    @Schema(description = "车型简介")
    private String description;

    @Schema(description = "最低价格，单位分", example = "15980000")
    private Long minPriceCents;

    @Schema(description = "最高价格，单位分", example = "22980000")
    private Long maxPriceCents;

    @Schema(description = "配置版本数量", example = "3")
    private Integer variantCount;

    @Schema(description = "最低价格口径的月供，单位分", example = "328000")
    private Long minMonthlyPaymentCents;

    @Schema(description = "价格展示文案", example = "18.98万起")
    private String priceText;

    @Schema(description = "月供展示文案", example = "月付3280")
    private String monthlyPaymentText;

    @Schema(description = "规格摘要", example = "620km · 后驱 · 智驾 Pro 版")
    private String specSummary;

    @Schema(description = "默认展示版本 ID", example = "10")
    private Long displayVariantId;

    @Schema(description = "默认展示版本名称", example = "智驾 Pro 版")
    private String displayVariantName;

    @Schema(description = "默认展示版本续航，单位 km", example = "620")
    private Integer displayRangeKm;

    @Schema(description = "默认展示版本座位数", example = "5")
    private Integer displaySeats;

    @Schema(description = "默认展示版本驱动形式", example = "后驱")
    private String displayDriveType;

    @Schema(description = "默认价格，单位分", example = "18980000")
    private Long defaultPrice;

    @Schema(description = "默认配置版本 ID", example = "10")
    private Long defaultVariantId;

    @Schema(description = "默认首付比例", example = "20")
    private Integer defaultDownPaymentRatio;

    @Schema(description = "默认分期年限", example = "3")
    private Integer defaultLoanYears;

    @ArraySchema(schema = @Schema(description = "配置版本", implementation = CarVariantVo.class))
    private List<CarVariantVo> variantList;
}
