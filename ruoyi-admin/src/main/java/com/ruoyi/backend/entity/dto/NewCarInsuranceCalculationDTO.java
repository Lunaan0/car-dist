package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 新车保险计算基础选择。
 *
 * <p>该对象不是独立表，而是序列化到 car_insurance_policy.coverage_snapshot_json，
 * 使一条现有保单记录同时保存客户选择、各项保费和总保费的计算快照。</p>
 */
@Data
public class NewCarInsuranceCalculationDTO {

    /** 裸车价，单位：分。 */
    @NotNull(message = "裸车价不能为空")
    @Min(value = 0, message = "裸车价不能小于零")
    private Long vehiclePriceCents;

    @NotBlank(message = "车辆类型不能为空")
    @Pattern(regexp = "fuel|new_energy", message = "车辆类型只能为fuel或new_energy")
    private String vehicleType;

    @NotBlank(message = "三者险保额不能为空")
    @Pattern(regexp = "million_100|million_200|million_300|million_500", message = "三者险保额档位不正确")
    private String thirdPartyCoverage;

    @NotBlank(message = "座位险额度不能为空")
    @Pattern(regexp = "per_seat_10_thousand|per_seat_50_thousand|per_seat_100_thousand|per_seat_200_thousand", message = "座位险额度档位不正确")
    private String seatCoverage;

    @Size(max = 3, message = "附加险选择数量不能超过3项")
    private List<@Pattern(regexp = "medical_expenses_outside_social_insurance|tire_damage|holiday_third_party_double", message = "附加险编码不正确") String> additionalCoverages;
}
