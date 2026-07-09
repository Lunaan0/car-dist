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

    @Schema(description = "首付比例，单位百分比", example = "20")
    private Integer downPaymentRatio;

    @Schema(description = "分期年限", example = "3")
    private Integer loanYears;

    @Schema(description = "首付金额，单位分", example = "3796000")
    private Long downPaymentCents;

    @Schema(description = "贷款总额，单位分", example = "15184000")
    private Long loanAmountCents;

    @Schema(description = "年利率，单位百分比", example = "4.9")
    private Double loanRate;

    @Schema(description = "月供，单位分", example = "454600")
    private Long monthlyPaymentCents;

    @Schema(description = "利息总额，单位分", example = "1181200")
    private Long totalInterestCents;

    @Schema(description = "购置税，单位分", example = "0")
    private Long taxCents;

    @Schema(description = "首年保险，单位分", example = "600000")
    private Long insuranceCents;

    @Schema(description = "上牌费，单位分", example = "50000")
    private Long licenseFeeCents;

    @Schema(description = "落地总价，单位分", example = "19630000")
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
