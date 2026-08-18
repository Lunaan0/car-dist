package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class DividendBatchSettleDTO {
    @Size(max = 500, message = "结算备注不能超过500个字符")
    private String remark;
}
