package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AppFreeCarApplyDTO {
    @NotNull(message = "兑换门店不能为空")
    private Long storeId;
    @NotNull(message = "方案版本不能为空")
    private Integer expectedRevision;
}
