package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/** 配件订单实际进度提交参数。 */
@Data
public class SalesmanAccessoryOrderProgressDTO {

    /** 仅记录真实发生的节点，不接受预计送货或预计安装时间。 */
    @NotBlank(message = "进度动作不能为空")
    @Pattern(regexp = "paid|shipped|installed|completed", message = "进度动作不合法")
    private String action;
}
