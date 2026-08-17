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

    @Schema(description = "首付比例，单位百分比；贷款年限大于0时，0表示零首付贷款", example = "20")
    private Integer downPaymentRatio;

    @Schema(description = "分期期限，单位年", example = "3")
    private Integer loanYears;

    @Deprecated
    @Schema(description = "兼容字段：购车需自付合计，单位分；新客户端请使用 upfrontPaymentCents", example = "5128000")
    private Long downPaymentCents;

    @Schema(description = "车辆首付金额，单位分，仅按裸车价乘首付比例计算，不含税费、保险和上牌费；零首付时为0",
        example = "3796000")
    private Long vehicleDownPaymentCents;

    @Schema(description = "购车需自付合计，单位分；按揭为车辆首付加三项落地费用，零首付时仅含三项费用，全款为落地总价",
        example = "5128000")
    private Long upfrontPaymentCents;

    @Schema(description = "购车定金，单位分；试算及后台尚未确认定金时为空", example = "500000")
    private Long depositCents;

    @Schema(description = "支付定金后的后续应付差额，单位分；定金尚未确认时为空", example = "4628000")
    private Long remainingUpfrontCents;

    @Schema(description = "月还款，单位分", example = "457800")
    private Long monthlyPaymentCents;

    @Schema(description = "贷款利息，单位分", example = "1296800")
    private Long totalInterestCents;

    @Schema(description = "落地总价，单位分，包含车辆、购置税、保险预估和上牌服务费，不含贷款利息", example = "20690000")
    private Long totalLandingCents;

    /** 落地费用、贷款本金和计价规则的原始快照字段。 */
    private Long purchaseTaxCents;
    private Long insuranceCents;
    private Long licenseServiceFeeCents;
    private Long financedPrincipalCents;
    private String taxRuleVersion;
    private String insuranceRuleVersion;
    private String thirdPartyCoverage;
    private String seatCoverage;
    private java.util.List<String> additionalCoverages;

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
