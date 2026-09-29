package com.ruoyi.server.entity.dto;

import com.ruoyi.server.enums.ContractBizType;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 为尚未映射业务对象的历史合同补充本地关联。 */
@Data
public class ContractBusinessAssociationDTO {
    @NotNull(message = "业务关联类型不能为空")
    private ContractBizType bizType;

    @NotNull(message = "业务对象不能为空")
    private Long bizId;
}
