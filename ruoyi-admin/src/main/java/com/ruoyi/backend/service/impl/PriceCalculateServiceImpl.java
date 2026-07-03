package com.ruoyi.backend.service.impl;

import com.ruoyi.backend.entity.domain.CarVariant;
import com.ruoyi.backend.entity.dto.CalculatePriceDto;
import com.ruoyi.backend.entity.vo.CalculatePriceVo;
import com.ruoyi.backend.mapper.CarVariantMapper;
import com.ruoyi.backend.service.PriceCalculateService;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Service
@RequiredArgsConstructor
public class PriceCalculateServiceImpl implements PriceCalculateService {

    private final CarVariantMapper carVariantMapper;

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
        CarVariant variant = getVariant(request.getVariantId());
        long carPrice = variant.getPriceCents();
        int downPaymentRatio = request.getDownPaymentRatio();
        int loanYears = request.getLoanYears();

        long downPayment = percentOf(carPrice, downPaymentRatio);
        long loanAmount = carPrice - downPayment;
        long monthlyPayment = calculateMonthlyPayment(loanAmount, loanYears, defaultLoanRate);
        long totalInterest = monthlyPayment * loanYears * 12L - loanAmount;
        long tax = calculateTax(carPrice);
        long insurance = calculateInsurance(carPrice);
        long totalLanding = downPayment + tax + insurance + licenseFeeCents;

        return buildResponse(variant, downPaymentRatio, loanYears, carPrice, downPayment, loanAmount,
            monthlyPayment, totalInterest, tax, insurance, totalLanding);
    }

    @Override
    public CalculatePriceVo calculateFullPayment(Long variantId) {
        CarVariant variant = getVariant(variantId);
        long carPrice = variant.getPriceCents();
        int downPaymentRatio = 100;
        int loanYears = 0;
        long downPayment = carPrice;
        long loanAmount = 0L;
        long monthlyPayment = 0L;
        long totalInterest = 0L;
        long tax = calculateTax(carPrice);
        long insurance = calculateInsurance(carPrice);
        long totalLanding = downPayment + tax + insurance + licenseFeeCents;

        return buildResponse(variant, downPaymentRatio, loanYears, carPrice, downPayment, loanAmount,
            monthlyPayment, totalInterest, tax, insurance, totalLanding);
    }

    @Override
    public Long getMinMonthlyPaymentCents(Long carPrice) {
        long downPayment = percentOf(carPrice, 40);
        long loanAmount = carPrice - downPayment;
        return calculateMonthlyPayment(loanAmount, 4, defaultLoanRate);
    }

    private CarVariant getVariant(Long variantId) {
        CarVariant variant = carVariantMapper.selectById(variantId);
        if (variant == null) {
            throw new ServiceException("未找到该配置版本");
        }
        return variant;
    }

    private long percentOf(long base, int percent) {
        return BigDecimal.valueOf(base)
            .multiply(BigDecimal.valueOf(percent).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP))
            .setScale(0, RoundingMode.HALF_UP)
            .longValue();
    }

    private long calculateMonthlyPayment(long loanAmount, int loanYears, double annualRate) {
        if (loanAmount <= 0 || loanYears <= 0) {
            return 0L;
        }
        double monthlyRate = annualRate / 100.0 / 12.0;
        int months = loanYears * 12;
        if (monthlyRate == 0) {
            return BigDecimal.valueOf(loanAmount)
                .divide(BigDecimal.valueOf(months), 0, RoundingMode.HALF_UP)
                .longValue();
        }
        double pow = Math.pow(1 + monthlyRate, months);
        double amount = loanAmount * (monthlyRate * pow) / (pow - 1);
        return BigDecimal.valueOf(amount).setScale(0, RoundingMode.HALF_UP).longValue();
    }

    private long calculateTax(long carPrice) {
        return BigDecimal.valueOf(carPrice)
            .divide(BigDecimal.valueOf(1.13), 0, RoundingMode.HALF_UP)
            .multiply(BigDecimal.valueOf(taxRate))
            .setScale(0, RoundingMode.HALF_UP)
            .longValue();
    }

    private long calculateInsurance(long carPrice) {
        return BigDecimal.valueOf(carPrice)
            .multiply(BigDecimal.valueOf(insuranceRate))
            .setScale(0, RoundingMode.HALF_UP)
            .longValue();
    }

    private CalculatePriceVo buildResponse(CarVariant variant,
                                           int downPaymentRatio,
                                           int loanYears,
                                           long carPrice,
                                           long downPayment,
                                           long loanAmount,
                                           long monthlyPayment,
                                           long totalInterest,
                                           long tax,
                                           long insurance,
                                           long totalLanding) {
        CalculatePriceVo resp = new CalculatePriceVo();
        resp.setVariantName(variant.getName());
        resp.setCarPriceCents(carPrice);
        resp.setCarPriceDisplay(CalculatePriceVo.toWan(carPrice) + "万");
        resp.setDownPaymentRatio(downPaymentRatio);
        resp.setLoanYears(loanYears);
        resp.setDownPaymentCents(downPayment);
        resp.setDownPaymentDisplay(CalculatePriceVo.toWan(downPayment) + "万");
        resp.setLoanAmountCents(loanAmount);
        resp.setLoanAmountDisplay(CalculatePriceVo.toWan(loanAmount) + "万");
        resp.setLoanRate(defaultLoanRate);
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
