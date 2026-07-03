package com.ruoyi.backend.entity.vo;

import com.ruoyi.backend.enums.CarCategory;
import com.ruoyi.backend.enums.CarStatus;
import lombok.Data;

import java.util.List;

/**
 * 车型详情展示 VO
 *
 * @author codex
 */
@Data
public class CarModelDetailVo {

    private Long id;

    private String code;

    private String name;

    private String imagePath;

    private String brand;

    private CarCategory category;

    private CarStatus status;

    private String statusText;

    private String description;

    private Long minPriceCents;

    private Long maxPriceCents;

    private Integer variantCount;

    private Long minMonthlyPaymentCents;

    private String priceText;

    private String monthlyPaymentText;

    private String specSummary;

    private Long displayVariantId;

    private String displayVariantName;

    private Integer displayRangeKm;

    private Integer displaySeats;

    private String displayDriveType;

    private Long defaultPrice;

    private Long defaultVariantId;

    private Integer defaultDownPaymentRatio;

    private Integer defaultLoanYears;

    private List<CarVariantVo> variantList;
}
