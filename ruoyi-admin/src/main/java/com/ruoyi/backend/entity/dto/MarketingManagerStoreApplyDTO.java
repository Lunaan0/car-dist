package com.ruoyi.backend.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 车主或业务员达标后选择门店分公司并提交营销主管加入申请。 */
@Data
@Schema(description = "营销主管选择门店并提交审核")
public class MarketingManagerStoreApplyDTO {

    @NotNull(message = "请选择要加入的门店分公司")
    @Schema(description = "后台分公司主体管理中的门店分公司 ID")
    private Long companyId;
}
