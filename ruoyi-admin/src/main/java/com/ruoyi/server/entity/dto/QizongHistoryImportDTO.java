package com.ruoyi.server.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import com.ruoyi.server.enums.ContractType;
import lombok.Data;

/** 先将已知企宗流程登记为合同台账；业务对象可在流程登记后补充。 */
@Data
public class QizongHistoryImportDTO {
    @NotBlank(message = "企宗流程编号不能为空")
    private String flowId;

    @NotNull(message = "合同类型不能为空")
    private ContractType contractType;

    @NotNull(message = "请选择企宗签约主体")
    @Positive(message = "企宗签约主体无效")
    private Long companyId;
}
