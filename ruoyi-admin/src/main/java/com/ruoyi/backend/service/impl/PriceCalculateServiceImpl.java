package com.ruoyi.backend.service.impl;

import com.ruoyi.backend.entity.domain.CarVariant;
import com.ruoyi.backend.entity.dto.CalculatePriceDto;
import com.ruoyi.backend.entity.vo.CalculatePriceVo;
import com.ruoyi.backend.service.PriceCalculateService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.backend.mapper.CarVariantMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;



@Service
@RequiredArgsConstructor
public class PriceCalculateServiceImpl implements PriceCalculateService {

    private final CarVariantMapper carVariantMapper;

    // ==================== 全局算价参数（从 yml 读取） ====================

    @Value("${car.tax-rate:0.10}")
    private double taxRate;

    @Value("${car.insurance-rate:0.035}")
    private double insuranceRate;

    @Value("${car.license-fee-cents:50000}")
    private long licenseFeeCents;

    @Value("${car.default-loan-rate:4.9}")
    private double defaultLoanRate;

    @Override
    public CalculatePriceVo calculate(CalculatePriceDto request) {

        // 1. 根据 variantId 查配置版本，拿到车价
        CarVariant variant = carVariantMapper.selectById(request.getVariantId());
        if (variant == null) {
            throw new ServiceException("未找到该配置版本");
        }
        long carPrice = variant.getPriceCents();               // 车价（分）
        double ratio = request.getDownPaymentRatio() / 100.0;  // 首付比例
        int years = request.getLoanYears();                    // 年限
        double rate = defaultLoanRate;                         // 年利率（%）

        // 2. 计算首付
        long downPayment = BigDecimal.valueOf(carPrice)
                .multiply(BigDecimal.valueOf(ratio))
                .setScale(0, BigDecimal.ROUND_HALF_UP)
                .longValue();

        long loanAmount = carPrice - downPayment;

        // 3. 等额本息算月供和利息
        double monthlyRate = rate / 100.0 / 12.0;
        int months = years * 12;
        long monthlyPayment;
        long totalInterest;

        if (monthlyRate == 0) {
            // 免息
            monthlyPayment = loanAmount / months;
            totalInterest = 0L;
        } else {
            double pow = Math.pow(1 + monthlyRate, months);
            double mp = loanAmount * (monthlyRate * pow) / (pow - 1);
            monthlyPayment = BigDecimal.valueOf(mp).setScale(0, BigDecimal.ROUND_HALF_UP).longValue();
            totalInterest = monthlyPayment * months - loanAmount;
        }

        // 4. 购置税（含增值税换算）：车价 / 1.13 × 税率
        long tax = BigDecimal.valueOf(carPrice)
                .divide(BigDecimal.valueOf(1.13), 0, BigDecimal.ROUND_HALF_UP)
                .multiply(BigDecimal.valueOf(taxRate))
                .setScale(0, BigDecimal.ROUND_HALF_UP)
                .longValue();

        // 5. 保险
        long insurance = BigDecimal.valueOf(carPrice)
                .multiply(BigDecimal.valueOf(insuranceRate))
                .setScale(0, BigDecimal.ROUND_HALF_UP)
                .longValue();

        // 6. 落地总价 = 首付 + 贷款总额 + 利息 + 税 + 保险 + 上牌
        long totalLanding = downPayment + tax + insurance + licenseFeeCents;

        // 7. 组装返回
        CalculatePriceVo resp = new CalculatePriceVo();
        resp.setVariantName(variant.getName());
        resp.setCarPriceCents(carPrice);
        resp.setCarPriceDisplay(CalculatePriceVo.toWan(carPrice) + "万");
        resp.setDownPaymentRatio(request.getDownPaymentRatio());
        resp.setLoanYears(years);
        resp.setDownPaymentCents(downPayment);
        resp.setDownPaymentDisplay(CalculatePriceVo.toWan(downPayment) + "万");
        resp.setLoanAmountCents(loanAmount);
        resp.setLoanAmountDisplay(CalculatePriceVo.toWan(loanAmount) + "万");
        resp.setLoanRate(rate);
        resp.setMonthlyPaymentCents(monthlyPayment);
        resp.setMonthlyPaymentDisplay(CalculatePriceVo.toYuan(monthlyPayment) + "元");
        resp.setTotalInterestCents(totalInterest);
        resp.setTotalInterestDisplay(CalculatePriceVo.toYuan(totalInterest) + "元");
        resp.setTaxCents(tax);
        resp.setTaxDisplay(CalculatePriceVo.toYuan(tax) + "元");
        resp.setInsuranceCents(insurance);
        resp.setInsuranceDisplay(CalculatePriceVo.toYuan(insurance) + "元");
        resp.setLicenseFeeCents(licenseFeeCents);
        resp.setLicenseFeeDisplay(CalculatePriceVo.toYuan(licenseFeeCents) + "元");
        resp.setTotalLandingCents(totalLanding);
        resp.setTotalLandingDisplay(CalculatePriceVo.toWan(totalLanding) + "万");
        return resp;
    }
}