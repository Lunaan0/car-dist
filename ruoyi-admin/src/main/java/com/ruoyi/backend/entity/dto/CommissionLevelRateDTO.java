package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class CommissionLevelRateDTO {

    /**
     * 兼容旧版配置。总部是出款方而非分佣受益层级，新配置必须保存为 0；
     * 未分配份额由计算结果记入总部平台留存账户。
     */
    @NotNull(message = "总部兼容比例不能为空")
    @DecimalMin(value = "0.00", message = "总部兼容比例不能小于0")
    @DecimalMax(value = "0.00", message = "总部不是分佣受益层级，兼容比例必须为0")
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

    /** 分销商层级由扩展配置按需提供，旧版六级配置缺省时保持为空。 */
    @DecimalMin(value = "0.00", message = "分销商分佣比例不能小于0")
    @DecimalMax(value = "100.00", message = "分销商分佣比例不能大于100")
    private BigDecimal distributorRate;
}
