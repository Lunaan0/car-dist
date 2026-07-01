package com.ruoyi.backend.entity.vo;

import lombok.Data;

@Data
public class CalculatePriceVo {

    /** 配置版本名称 */
    private String variantName;

    /** 车价（分） */
    private Long carPriceCents;

    /** 车价（万元，显示用） */
    private String carPriceDisplay;

    /** 首付比例（%） */
    private Integer downPaymentRatio;

    /** 分期年限 */
    private Integer loanYears;

    /** 首付金额（分） */
    private Long downPaymentCents;

    /** 首付金额（万元，显示用） */
    private String downPaymentDisplay;

    /** 贷款总额（分） */
    private Long loanAmountCents;

    /** 贷款总额（万元，显示用） */
    private String loanAmountDisplay;

    /** 年利率（%，如 4.9） */
    private Double loanRate;

    /** 月供（分） */
    private Long monthlyPaymentCents;

    /** 月供（元，显示用） */
    private String monthlyPaymentDisplay;

    /** 利息总额（分） */
    private Long totalInterestCents;

    /** 利息总额（元，显示用） */
    private String totalInterestDisplay;

    /** 购置税（分） */
    private Long taxCents;

    /** 购置税（元，显示用） */
    private String taxDisplay;

    /** 首年保险（分） */
    private Long insuranceCents;

    /** 首年保险（元，显示用） */
    private String insuranceDisplay;

    /** 上牌费（分） */
    private Long licenseFeeCents;

    /** 上牌费（元，显示用） */
    private String licenseFeeDisplay;

    /** 落地总价（分） */
    private Long totalLandingCents;

    /** 落地总价（万元，显示用） */
    private String totalLandingDisplay;

    // ====== 快捷转换方法 ======

    public static String toWan(Long cents) {
        if (cents == null) return "0";
        return String.format("%.2f", cents / 1000000d);
    }

    public static String toYuan(Long cents) {
        if (cents == null) return "0";
        return String.format("%.2f", cents / 100d);
    }
}