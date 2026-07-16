package com.ruoyi.backend.service.impl;

import com.ruoyi.backend.entity.domain.CarVariant;
import com.ruoyi.backend.entity.domain.CarSalePackage;
import com.ruoyi.backend.entity.dto.CalculatePriceDto;
import com.ruoyi.backend.entity.vo.CalculatePriceVo;
import com.ruoyi.backend.mapper.CarVariantMapper;
import com.ruoyi.backend.service.PriceCalculateService;
import com.ruoyi.backend.service.ICarSalePackageService;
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
    private final ICarSalePackageService carSalePackageService;

    @Value("${car.default-loan-rate:4.9}")
    private double defaultLoanRate;

    /**
     * 采用等额本息方式计算贷款方案。
     *
     * <p>首付金额及月供都在服务端按分四舍五入，订单创建时直接持久化该快照，
     * 以免后续默认利率变更导致历史订单与下单时确认的金额不一致。</p>
     */
    @Override
    public CalculatePriceVo calculate(CalculatePriceDto priceDto) {
        CarVariant variant = getVariant(priceDto.getVariantId());
        CarSalePackage salePackage = resolvePackage(priceDto.getPackageId(), variant);
        long carPrice = resolveEffectivePrice(variant, salePackage);
        int downPaymentRatio = priceDto.getDownPaymentRatio();
        int loanYears = priceDto.getLoanYears();

        // 前端未选择金融方案时，只回传车辆基础价格信息，不生成贷款相关金额。
        if (downPaymentRatio <= 0 && loanYears <= 0) {
            return buildResponse(variant, salePackage, 0, 0, carPrice, 0L, 0L, 0L, carPrice);
        }

        long downPayment = percentOf(carPrice, downPaymentRatio);
        long loanAmount = carPrice - downPayment;
        long monthlyPayment = calculateMonthlyPayment(loanAmount, loanYears, defaultLoanRate);
        long totalInterest = Math.max(0L, monthlyPayment * loanYears * 12L - loanAmount);

        return buildResponse(variant, salePackage, downPaymentRatio, loanYears, carPrice, downPayment,
            monthlyPayment, totalInterest, carPrice);
    }

    /**
     * 全款订单的首付金额等于车价；贷款相关字段统一归零，便于调用方按同一数据结构消费。
     */
    @Override
    public CalculatePriceVo calculateFullPayment(Long variantId) {
        return calculateFullPayment(variantId, null);
    }

    @Override
    public CalculatePriceVo calculateFullPayment(Long variantId, Long packageId) {
        CarVariant variant = getVariant(variantId);
        CarSalePackage salePackage = resolvePackage(packageId, variant);
        long carPrice = resolveEffectivePrice(variant, salePackage);
        return buildResponse(variant, salePackage, 100, 0, carPrice, carPrice, 0L, 0L, carPrice);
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

    /**
     * 计算百分比金额并按分四舍五入。
     *
     * <p>不能使用 {@code base * percent / 100} 的整数运算，因为其会直接截断小数，
     * 在首付金额等涉及资金结算的场景会系统性低估金额。</p>
     */
    private long percentOf(long base, int percent) {
        return BigDecimal.valueOf(base)
            .multiply(BigDecimal.valueOf(percent).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP))
            .setScale(0, RoundingMode.HALF_UP)
            .longValue();
    }

    /**
     * 依据等额本息公式计算每期应还金额。
     *
     * <p>年利率为零时退化为贷款本金平均分摊，避免分母为零；调用方已完成贷款参数校验，
     * 此处仍对非正本金和期限兜底返回零，确保预览场景不会产生非法金额。</p>
     */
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

    private CarSalePackage resolvePackage(Long packageId, CarVariant variant) {
        return packageId == null ? null : carSalePackageService.getAvailablePackage(packageId, variant.getId());
    }

    private long resolveEffectivePrice(CarVariant variant, CarSalePackage salePackage) {
        long adjustment = salePackage == null ? 0L : salePackage.getPriceAdjustmentCents();
        long effectivePrice = variant.getPriceCents() + adjustment;
        if (effectivePrice < 0) {
            throw new ServiceException("套餐优惠金额不能使成交车价小于0");
        }
        return effectivePrice;
    }

    private CalculatePriceVo buildResponse(CarVariant variant,
                                           CarSalePackage salePackage,
                                           int downPaymentRatio,
                                           int loanYears,
                                           long carPrice,
                                           long downPayment,
                                           long monthlyPayment,
                                           long totalInterest,
                                           long totalPrice) {
        CalculatePriceVo resp = new CalculatePriceVo();
        resp.setVariantName(variant.getName());
        resp.setCarPriceCents(carPrice);
        resp.setPackageId(salePackage == null ? null : salePackage.getId());
        resp.setPackageName(salePackage == null ? null : salePackage.getPackageName());
        resp.setPackageAdjustmentCents(salePackage == null ? 0L : salePackage.getPriceAdjustmentCents());
        resp.setDownPaymentRatio(downPaymentRatio);
        resp.setLoanYears(loanYears);
        resp.setDownPaymentCents(downPayment);
        resp.setMonthlyPaymentCents(monthlyPayment);
        resp.setTotalInterestCents(totalInterest);
        // 当前 App 卡片里的“总价”口径只表示车身价，不叠加税费、保险、上牌费等附加成本。
        resp.setTotalLandingCents(totalPrice);
        return resp;
    }
}
