package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "车辆价格试算结果")
public class CalculatePriceVo {

    @Schema(description = "配置版本名称", example = "智驾 Pro 版")
    private String variantName;

    @Schema(description = "车价，单位分", example = "18980000")
    private Long carPriceCents;

    @Schema(description = "所选销售套餐ID，不选择套餐时为空")
    private Long packageId;

    @Schema(description = "所选销售套餐名称，不选择套餐时为空")
    private String packageName;

    @Schema(description = "套餐对裸车价的调整，单位分；正数加价、负数优惠")
    private Long packageAdjustmentCents;

    @Schema(description = "首付比例，单位百分比", example = "20")
    private Integer downPaymentRatio;

    @Schema(description = "分期期限，单位年", example = "3")
    private Integer loanYears;

    @Schema(description = "首付金额，单位分", example = "3796000")
    private Long downPaymentCents;

    @Schema(description = "月还款，单位分", example = "457800")
    private Long monthlyPaymentCents;

    @Schema(description = "贷款利息，单位分", example = "1296800")
    private Long totalInterestCents;

    @Schema(description = "总价，单位分，仅包含车辆本身价格", example = "20690000")
    private Long totalLandingCents;

    public static String toWan(Long cents) {
        if (cents == null) {
            return "0";
        }
        return String.format("%.2f", cents / 1000000d);
    }

    public static String toYuan(Long cents) {
        if (cents == null) {
            return "0";
        }
        return String.format("%.2f", cents / 100d);
    }
}
