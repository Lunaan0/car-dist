package com.ruoyi.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.domain.CarSalePackage;
import com.ruoyi.backend.entity.domain.CarInsuranceProduct;
import com.ruoyi.backend.entity.domain.CarVariant;
import com.ruoyi.backend.entity.dto.CalculatePriceDto;
import com.ruoyi.backend.entity.vo.CalculatePriceVo;
import com.ruoyi.backend.enums.EnergyType;
import com.ruoyi.backend.mapper.CarInsuranceProductMapper;
import com.ruoyi.backend.mapper.CarVariantMapper;
import com.ruoyi.backend.utils.NewCarInsuranceCalculatorSupport;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/** 服务端一次性计算车辆、税费、保险、牌证与金融的不可变报价。 */
@Service
@RequiredArgsConstructor
public class PriceCalculateService {
    private static final int MAX_LOAN_YEARS = 7;
    private static final String TAX_RULE_VERSION = "purchase_tax_20260716";
    private static final String INSURANCE_RULE_VERSION = "new_car_v1";
    private static final ObjectMapper INSURANCE_CONFIG_MAPPER = new ObjectMapper();

    private final CarVariantMapper carVariantMapper;
    private final ICarSalePackageService carSalePackageService;
    private final CarInsuranceProductMapper carInsuranceProductMapper;
    private final LicenseServiceFeeConfigService licenseServiceFeeConfigService;

    @Value("${car.default-loan-rate:4.9}")
    private double defaultLoanRate;

    public CalculatePriceVo calculate(CalculatePriceDto dto) {
        CarVariant variant = getVariant(dto.getVariantId());
        CarSalePackage salePackage = resolvePackage(dto.getPackageId(), variant);
        long carPrice = resolveEffectivePrice(variant, salePackage);
        int downPaymentRatio = dto.getDownPaymentRatio() == null ? 0 : dto.getDownPaymentRatio();
        int loanYears = dto.getLoanYears() == null ? 0 : dto.getLoanYears();
        // 0% + 0年仍代表全款；0% + 正贷款年限代表裸车价全部进入贷款本金的零首付方案。
        boolean fullPayment = downPaymentRatio == 0 && loanYears == 0;
        if (!fullPayment && (downPaymentRatio < 0 || downPaymentRatio >= 100
            || loanYears <= 0 || loanYears > MAX_LOAN_YEARS)) {
            throw new ServiceException("贷款试算必须选择0至99%的首付比例和1至7年的贷款年限");
        }
        ExtraQuote extras = calculateExtras(variant, carPrice, dto);
        long totalLanding = Math.addExact(carPrice, extras.totalCents());

        if (fullPayment) {
            return buildResponse(variant, salePackage, 0, 0, carPrice, 0L,
                totalLanding, 0L, 0L, 0L, totalLanding, extras);
        }
        long vehicleDownPayment = percentOf(carPrice, downPaymentRatio);
        long financedPrincipal = carPrice - vehicleDownPayment;
        long upfrontAmount = Math.addExact(vehicleDownPayment, extras.totalCents());
        long monthlyPayment = calculateMonthlyPayment(financedPrincipal, loanYears, defaultLoanRate);
        long totalInterest = Math.max(0L, monthlyPayment * loanYears * 12L - financedPrincipal);
        return buildResponse(variant, salePackage, downPaymentRatio, loanYears, carPrice,
            vehicleDownPayment, upfrontAmount, financedPrincipal, monthlyPayment, totalInterest,
            totalLanding, extras);
    }

    public CalculatePriceVo calculateFullPayment(Long variantId) {
        return calculateFullPayment(variantId, null);
    }

    public CalculatePriceVo calculateFullPayment(Long variantId, Long packageId) {
        CalculatePriceDto dto = new CalculatePriceDto();
        dto.setVariantId(variantId);
        dto.setPackageId(packageId);
        dto.setDownPaymentRatio(0);
        dto.setLoanYears(0);
        return calculate(dto);
    }

    public Long getMinMonthlyPaymentCents(Long carPrice) {
        long downPayment = percentOf(carPrice, 40);
        return calculateMonthlyPayment(carPrice - downPayment, 4, defaultLoanRate);
    }

    private ExtraQuote calculateExtras(CarVariant variant, long carPriceCents, CalculatePriceDto dto) {
        boolean newEnergy = variant.getEnergyType() != EnergyType.FUEL
            && variant.getEnergyType() != EnergyType.HEV;
        BigDecimal divisor = new BigDecimal("11.3")
            .multiply(newEnergy ? new BigDecimal("2") : BigDecimal.ONE);
        long purchaseTax = BigDecimal.valueOf(carPriceCents)
            .divide(divisor, 0, RoundingMode.HALF_UP).longValueExact();

        String thirdParty = defaultText(dto.getThirdPartyCoverage(), "million_200");
        String seat = defaultText(dto.getSeatCoverage(), "per_seat_10_thousand");
        List<String> additional = dto.getAdditionalCoverages() == null ? List.of()
            : dto.getAdditionalCoverages().stream()
                .map(value -> defaultText(value, ""))
                .filter(value -> !value.isEmpty())
                .distinct().collect(Collectors.toList());
        try {
            Set<NewCarInsuranceCalculatorSupport.AdditionalCoverage> additions = additional.stream()
                .map(value -> NewCarInsuranceCalculatorSupport.AdditionalCoverage.valueOf(
                    value.toUpperCase(Locale.ROOT)))
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(
                    NewCarInsuranceCalculatorSupport.AdditionalCoverage.class)));
            var insurance = NewCarInsuranceCalculatorSupport.calculate(
                BigDecimal.valueOf(carPriceCents).movePointLeft(2),
                newEnergy ? NewCarInsuranceCalculatorSupport.VehicleType.NEW_ENERGY
                    : NewCarInsuranceCalculatorSupport.VehicleType.FUEL,
                NewCarInsuranceCalculatorSupport.ThirdPartyCoverage.valueOf(
                    thirdParty.toUpperCase(Locale.ROOT)),
                NewCarInsuranceCalculatorSupport.SeatCoverage.valueOf(
                    seat.toUpperCase(Locale.ROOT)),
                additions);
            long defaultInsuranceCents = insurance.totalPremium().movePointRight(2).longValueExact();
            long insuranceCents = resolveInsurancePremiumCents(dto, defaultInsuranceCents);
            return new ExtraQuote(purchaseTax, insuranceCents,
                licenseServiceFeeConfigService.getLicenseServiceFeeCents(), thirdParty, seat,
                List.copyOf(additional));
        } catch (IllegalArgumentException | ArithmeticException exception) {
            throw new ServiceException("Invalid new-car insurance selection");
        }
    }

    /**
     * 未选方案时沿用新车通用险种计算；选中方案后，保费必须完全取自该方案的保障项配置，
     * 才能让前端预估、下单落库和保险方案快照使用同一份金额口径。
     */
    private long resolveInsurancePremiumCents(CalculatePriceDto dto, long defaultInsuranceCents) {
        if (dto.getInsuranceProductId() == null) {
            return defaultInsuranceCents;
        }
        CarInsuranceProduct product = carInsuranceProductMapper.selectById(dto.getInsuranceProductId());
        if (product == null || !"enabled".equals(product.getStatus())) {
            throw new ServiceException("所选保险方案不存在或已停用，请重新选择");
        }
        if (product.getSuggestedPremiumCents() != null && product.getSuggestedPremiumCents() < 0) {
            throw new ServiceException("所选保险方案的建议保费不合法");
        }

        try {
            JsonNode config = INSURANCE_CONFIG_MAPPER.readTree(product.getCoverageConfigJson());
            if (config == null || !config.isArray() || config.isEmpty()) {
                return product.getSuggestedPremiumCents() == null
                    ? defaultInsuranceCents : product.getSuggestedPremiumCents();
            }

            Set<Long> requestedItemIds = new LinkedHashSet<>();
            if (dto.getInsuranceCoverageItemIds() != null) {
                for (Long itemId : dto.getInsuranceCoverageItemIds()) {
                    if (itemId == null || !requestedItemIds.add(itemId)) {
                        throw new ServiceException("保险保障项目不能为空且不能重复选择");
                    }
                }
            }

            Set<Long> availableItemIds = new LinkedHashSet<>();
            long totalPremiumCents = 0L;
            boolean includedCoverage = false;
            for (JsonNode item : config) {
                if (!item.isObject()) {
                    throw new ServiceException("所选保险方案的保障项配置异常，请重新选择");
                }
                JsonNode itemIdNode = item.path("coverageItemId");
                Long itemId = itemIdNode.canConvertToLong() ? itemIdNode.longValue() : null;
                if (itemId != null) {
                    availableItemIds.add(itemId);
                }
                if (!item.path("basicDefault").asBoolean(false)
                    && (itemId == null || !requestedItemIds.contains(itemId))) {
                    continue;
                }
                JsonNode premiumNode = item.path("premiumCents");
                if (!premiumNode.canConvertToLong() || premiumNode.longValue() < 0) {
                    throw new ServiceException("所选保险方案的保障项保费不合法");
                }
                totalPremiumCents = Math.addExact(totalPremiumCents, premiumNode.longValue());
                includedCoverage = true;
            }
            if (!availableItemIds.containsAll(requestedItemIds)) {
                throw new ServiceException("所选保障项目不属于当前保险方案，请重新选择");
            }
            return includedCoverage ? totalPremiumCents
                : (product.getSuggestedPremiumCents() == null ? 0L : product.getSuggestedPremiumCents());
        } catch (ServiceException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new ServiceException("所选保险方案的保障项配置异常，请重新选择");
        }
    }

    private CalculatePriceVo buildResponse(CarVariant variant, CarSalePackage salePackage,
                                            int downPaymentRatio, int loanYears,
                                            long carPrice, long vehicleDownPayment,
                                            long upfrontAmount,
                                            long financedPrincipal, long monthlyPayment,
                                            long totalInterest, long totalLanding,
                                            ExtraQuote extras) {
        CalculatePriceVo result = new CalculatePriceVo();
        result.setVariantName(variant.getName());
        result.setCarPriceCents(carPrice);
        result.setPackageId(salePackage == null ? null : salePackage.getId());
        result.setPackageName(salePackage == null ? null : salePackage.getPackageName());
        result.setPackageAdjustmentCents(salePackage == null ? 0L : salePackage.getPriceAdjustmentCents());
        result.setDownPaymentRatio(downPaymentRatio);
        result.setLoanYears(loanYears);
        // 旧字段继续保持历史的“购车需自付合计”含义；新客户端必须读取两个拆分字段。
        result.setDownPaymentCents(upfrontAmount);
        result.setVehicleDownPaymentCents(vehicleDownPayment);
        result.setUpfrontPaymentCents(upfrontAmount);
        // 定金由订单创建后由后台确认；试算阶段不得用历史固定金额误导用户。
        result.setDepositCents(null);
        result.setRemainingUpfrontCents(null);
        result.setFinancedPrincipalCents(financedPrincipal);
        result.setMonthlyPaymentCents(monthlyPayment);
        result.setTotalInterestCents(totalInterest);
        result.setTotalLandingCents(totalLanding);
        result.setPurchaseTaxCents(extras.purchaseTaxCents());
        result.setInsuranceCents(extras.insuranceCents());
        result.setLicenseServiceFeeCents(extras.licenseFeeCents());
        result.setTaxRuleVersion(TAX_RULE_VERSION);
        result.setInsuranceRuleVersion(INSURANCE_RULE_VERSION);
        result.setThirdPartyCoverage(extras.thirdPartyCoverage());
        result.setSeatCoverage(extras.seatCoverage());
        result.setAdditionalCoverages(extras.additionalCoverages());
        return result;
    }

    private CarVariant getVariant(Long variantId) {
        CarVariant variant = carVariantMapper.selectById(variantId);
        if (variant == null) throw new ServiceException("Vehicle variant does not exist");
        if (variant.getEnergyType() == null) throw new ServiceException("Vehicle energy type is not configured");
        return variant;
    }

    private CarSalePackage resolvePackage(Long packageId, CarVariant variant) {
        return packageId == null ? null : carSalePackageService.getAvailablePackage(packageId, variant.getId());
    }

    private long resolveEffectivePrice(CarVariant variant, CarSalePackage salePackage) {
        long adjustment = salePackage == null ? 0L : salePackage.getPriceAdjustmentCents();
        long effectivePrice = Math.addExact(variant.getPriceCents(), adjustment);
        if (effectivePrice < 0) throw new ServiceException("Package discount cannot make vehicle price negative");
        return effectivePrice;
    }

    private long percentOf(long base, int percent) {
        return BigDecimal.valueOf(base)
            .multiply(BigDecimal.valueOf(percent).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP))
            .setScale(0, RoundingMode.HALF_UP).longValue();
    }

    private long calculateMonthlyPayment(long principal, int years, double annualRate) {
        if (principal <= 0 || years <= 0) return 0L;
        double monthlyRate = annualRate / 100.0 / 12.0;
        int months = years * 12;
        if (monthlyRate == 0) {
            return BigDecimal.valueOf(principal)
                .divide(BigDecimal.valueOf(months), 0, RoundingMode.HALF_UP).longValue();
        }
        double power = Math.pow(1 + monthlyRate, months);
        return BigDecimal.valueOf(principal * (monthlyRate * power) / (power - 1))
            .setScale(0, RoundingMode.HALF_UP).longValue();
    }

    private String defaultText(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim().toLowerCase(Locale.ROOT);
    }

    private record ExtraQuote(long purchaseTaxCents, long insuranceCents, long licenseFeeCents,
                              String thirdPartyCoverage, String seatCoverage,
                              List<String> additionalCoverages) {
        private long totalCents() {
            return Math.addExact(Math.addExact(purchaseTaxCents, insuranceCents), licenseFeeCents);
        }
    }
}
