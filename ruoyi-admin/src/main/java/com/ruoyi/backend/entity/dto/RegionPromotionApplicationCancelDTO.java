package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 区域公司资格申请撤回参数；门店和后台撤回均需留下可追溯理由。 */
@Data
public class RegionPromotionApplicationCancelDTO {
    @NotBlank(message = "撤回理由不能为空")
    @Size(max = 500, message = "撤回理由不能超过500个字符")
    private String reason;
}
