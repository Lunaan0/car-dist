package com.ruoyi.backend.entity.dto;
import jakarta.validation.constraints.*;
import lombok.Data;
import java.util.List;
/** 保险方案维护参数；金额统一使用分。 */
@Data public class InsuranceProductSaveDTO {
    private Long id;
    @NotBlank @Size(max=100) private String insurerName;
    @NotBlank @Size(max=100) private String productName;
    @NotBlank @Size(max=32) private String insuranceType;
    @Size(max=10000) private String coverageContent;
    @Size(max=20000) private String coverageConfigJson;
    @Size(max=500) private String deductibleClause;
    @Min(0) private Long suggestedPremiumCents;
    @NotNull @DecimalMin("0") @DecimalMax("100") private Double commissionRate;
    @Pattern(regexp="enabled|disabled", message="方案状态只能为enabled或disabled") private String status;
    @Size(max=255) private String remark;
    /** 该产品包含的保障项目主数据ID。空集合表示暂不配置项目。 */
    private List<Long> coverageItemIds;

    /** 产品内保障项目、单项保费及基本险默认规则。 */
    private List<InsuranceProductCoverageSaveDTO> coverageItems;
}
