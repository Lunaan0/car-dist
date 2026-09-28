package com.ruoyi.server.entity.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** 将已知企宗历史合同流程关联到本地购车订单。 */
@Data
public class QizongHistoryImportDTO {
    @NotBlank(message = "企宗流程编号不能为空")
    private String flowId;

    @NotBlank(message = "购车订单号不能为空")
    private String orderNo;
}
