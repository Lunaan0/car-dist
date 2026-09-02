package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ProfitItemSaveDTO {
    private Long id;
    private Long carOrderId;
    private Long vehicleId;
    @NotBlank(message = "利润分类不能为空")
    private String category;
    @NotBlank(message = "来源类型不能为空")
    private String sourceType;
    private Long sourceId;
    @Size(max = 64, message = "来源单号不能超过64个字符")
    private String sourceNo;
    @NotNull(message = "收入金额不能为空")
    @Min(value = 0, message = "收入金额不能小于0")
    @Max(value = 100000000000L, message = "收入金额超出允许范围")
    private Long revenueCents;
    @Min(value = 0, message = "成本金额不能小于0")
    @Max(value = 100000000000L, message = "成本金额超出允许范围")
    private Long costCents;
    @Min(value = 0, message = "经营税费不能小于0")
    private Long businessTaxCents;
    @Min(value = 0, message = "佣金支出不能小于0")
    private Long commissionExpenseCents;
    @Min(value = 0, message = "代收代付金额不能小于0")
    private Long passThroughCents;
    @NotNull(message = "利润率分母金额不能为空")
    @Min(value = 0, message = "利润率分母金额不能小于0")
    @Max(value = 100000000000L, message = "利润率分母金额超出允许范围")
    private Long marginBaseCents;
    @NotNull(message = "业务发生时间不能为空")
    private LocalDateTime occurredTime;
    @Size(max = 500, message = "备注不能超过500个字符")
    private String remark;
}
