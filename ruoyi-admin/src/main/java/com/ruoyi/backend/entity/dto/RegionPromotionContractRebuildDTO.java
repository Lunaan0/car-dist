package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 后台重建异常区域经营协议时提交的审计原因。 */
@Data
public class RegionPromotionContractRebuildDTO {
    @NotBlank(message = "重建原因不能为空")
    @Size(max = 500, message = "重建原因不能超过500个字符")
    private String reason;
}
