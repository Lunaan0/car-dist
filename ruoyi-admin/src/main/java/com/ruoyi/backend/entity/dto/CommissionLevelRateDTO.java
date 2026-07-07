package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class CommissionLevelRateDTO {

    @NotNull(message = "总部分佣比例不能为空")
    @DecimalMin(value = "0.00", message = "总部分佣比例不能小于0")
    @DecimalMax(value = "100.00", message = "总部分佣比例不能大于100")
    private BigDecimal headquartersRate;

    @NotNull(message = "省代分佣比例不能为空")
    @DecimalMin(value = "0.00", message = "省代分佣比例不能小于0")
    @DecimalMax(value = "100.00", message = "省代分佣比例不能大于100")
    private BigDecimal provinceRate;

    @NotNull(message = "市代分佣比例不能为空")
    @DecimalMin(value = "0.00", message = "市代分佣比例不能小于0")
    @DecimalMax(value = "100.00", message = "市代分佣比例不能大于100")
    private BigDecimal cityRate;

    @NotNull(message = "区县代分佣比例不能为空")
    @DecimalMin(value = "0.00", message = "区县代分佣比例不能小于0")
    @DecimalMax(value = "100.00", message = "区县代分佣比例不能大于100")
    private BigDecimal districtRate;

    @NotNull(message = "门店分佣比例不能为空")
    @DecimalMin(value = "0.00", message = "门店分佣比例不能小于0")
    @DecimalMax(value = "100.00", message = "门店分佣比例不能大于100")
    private BigDecimal storeRate;

    @NotNull(message = "业务员分佣比例不能为空")
    @DecimalMin(value = "0.00", message = "业务员分佣比例不能小于0")
    @DecimalMax(value = "100.00", message = "业务员分佣比例不能大于100")
    private BigDecimal salesmanRate;
}
