package com.ruoyi.backend.utils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * 新车保险报价计算支持类。
 *
 * <p>本类只覆盖 6 座以内家用小车的首年新车报价，不处理续保折扣、出险浮动、地区差异、
 * 税费或保险公司实时核保。所有金额统一使用“元”作为原始数值单位，调用方展示时自行格式化，
 * 避免在后端拼接货币符号或展示文案。</p>
 */
public final class NewCarInsuranceCalculatorSupport {

    /** 6 座以内家用小车首年交强险，燃油与新能源统一。 */
    public static final BigDecimal COMPULSORY_INSURANCE_PREMIUM = new BigDecimal("950.00");

    private static final BigDecimal FUEL_DAMAGE_RATE = new BigDecimal("0.0195");
    private static final BigDecimal NEW_ENERGY_DAMAGE_RATE = new BigDecimal("0.0225");

    private NewCarInsuranceCalculatorSupport() {
    }

    /**
     * 按既定的新车报价规则计算保费明细。
     *
     * <p>车损险是唯一按裸车价变化的险种。为了保证门店口算、Excel 与接口结果一致，
     * 车损险在乘以费率后统一按四舍五入保留两位小数，最后再与其他固定保费求和。</p>
     *
     * @param vehiclePrice 裸车价，单位：元，必须大于或等于零
     * @param vehicleType 车辆类型
     * @param thirdPartyCoverage 第三者责任险保额档位
     * @param seatCoverage 每座座位险保额档位，按 5 座家用车固定报价
     * @param additionalCoverages 勾选的附加险；可传 {@code null}，表示不选附加险
     * @return 各险种保费及总保费，金额单位均为元
     * @throws IllegalArgumentException 入参为空或裸车价为负数时抛出
     */
    public static CalculationResult calculate(BigDecimal vehiclePrice,
                                              VehicleType vehicleType,
                                              ThirdPartyCoverage thirdPartyCoverage,
                                              SeatCoverage seatCoverage,
                                              Set<AdditionalCoverage> additionalCoverages) {
        validate(vehiclePrice, vehicleType, thirdPartyCoverage, seatCoverage);

        BigDecimal normalizedVehiclePrice = vehiclePrice.setScale(2, RoundingMode.HALF_UP);
        BigDecimal thirdPartyPremium = thirdPartyCoverage.getPremium(vehicleType);
        BigDecimal damagePremium = normalizedVehiclePrice
            .multiply(vehicleType == VehicleType.FUEL ? FUEL_DAMAGE_RATE : NEW_ENERGY_DAMAGE_RATE)
            .setScale(2, RoundingMode.HALF_UP);
        BigDecimal seatPremium = seatCoverage.getPremium();
        BigDecimal additionalPremium = calculateAdditionalPremium(additionalCoverages);
        BigDecimal totalPremium = COMPULSORY_INSURANCE_PREMIUM
            .add(thirdPartyPremium)
            .add(damagePremium)
            .add(seatPremium)
            .add(additionalPremium)
            .setScale(2, RoundingMode.HALF_UP);

        return new CalculationResult(normalizedVehiclePrice, COMPULSORY_INSURANCE_PREMIUM,
            thirdPartyPremium, damagePremium, seatPremium, additionalPremium, totalPremium);
    }

    private static void validate(BigDecimal vehiclePrice, VehicleType vehicleType,
                                 ThirdPartyCoverage thirdPartyCoverage, SeatCoverage seatCoverage) {
        if (vehiclePrice == null || vehicleType == null || thirdPartyCoverage == null || seatCoverage == null) {
            throw new IllegalArgumentException("新车保险报价参数不能为空");
        }
        if (vehiclePrice.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("裸车价不能小于零");
        }
    }

    private static BigDecimal calculateAdditionalPremium(Set<AdditionalCoverage> additionalCoverages) {
        if (additionalCoverages == null || additionalCoverages.isEmpty()) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
        }
        return additionalCoverages.stream()
            .map(AdditionalCoverage::getPremium)
            .reduce(BigDecimal.ZERO, BigDecimal::add)
            .setScale(2, RoundingMode.HALF_UP);
    }

    /** 车辆能源类型。 */
    public enum VehicleType {
        FUEL,
        NEW_ENERGY
    }

    /** 第三者责任险保额档位及深圳新车首年固定保费，单位：元。 */
    public enum ThirdPartyCoverage {
        MILLION_100("980.00", "1050.00"),
        MILLION_200("1200.00", "1280.00"),
        MILLION_300("1360.00", "1450.00"),
        MILLION_500("1520.00", "1630.00");

        private final BigDecimal fuelPremium;
        private final BigDecimal newEnergyPremium;

        ThirdPartyCoverage(String fuelPremium, String newEnergyPremium) {
            this.fuelPremium = new BigDecimal(fuelPremium);
            this.newEnergyPremium = new BigDecimal(newEnergyPremium);
        }

        private BigDecimal getPremium(VehicleType vehicleType) {
            return vehicleType == VehicleType.FUEL ? fuelPremium : newEnergyPremium;
        }
    }

    /** 5 座家用车的每座座位险额度及全车年保费，单位：元。 */
    public enum SeatCoverage {
        PER_SEAT_10_THOUSAND("140.00"),
        PER_SEAT_50_THOUSAND("220.00"),
        PER_SEAT_100_THOUSAND("310.00"),
        PER_SEAT_200_THOUSAND("450.00");

        private final BigDecimal premium;

        SeatCoverage(String premium) {
            this.premium = new BigDecimal(premium);
        }

        private BigDecimal getPremium() {
            return premium;
        }
    }

    /** 新车统一固定价附加险，单位：元。 */
    public enum AdditionalCoverage {
        MEDICAL_EXPENSES_OUTSIDE_SOCIAL_INSURANCE("95.00"),
        TIRE_DAMAGE("75.00"),
        HOLIDAY_THIRD_PARTY_DOUBLE("60.00");

        private final BigDecimal premium;

        AdditionalCoverage(String premium) {
            this.premium = new BigDecimal(premium);
        }

        private BigDecimal getPremium() {
            return premium;
        }
    }

    /**
     * 报价计算结果。字段全部为未经格式化的金额原始值，便于接口、Excel 导出与后续落库共用。
     */
    public record CalculationResult(BigDecimal vehiclePrice, BigDecimal compulsoryInsurancePremium,
                                    BigDecimal thirdPartyPremium, BigDecimal damagePremium,
                                    BigDecimal seatPremium, BigDecimal additionalPremium,
                                    BigDecimal totalPremium) {
    }

    /** 便于调用方构建包含全部附加险的集合。 */
    public static Set<AdditionalCoverage> allAdditionalCoverages() {
        return Collections.unmodifiableSet(EnumSet.allOf(AdditionalCoverage.class));
    }
}
