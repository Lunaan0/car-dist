package com.ruoyi.backend.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 车主达标后选择门店分公司并提交营销主管加入申请。 */
@Data
@Schema(description = "营销主管选择门店并提交审核")
public class MarketingManagerStoreApplyDTO {

    @NotNull(message = "请选择要加入的门店分公司")
    @Schema(description = "后台分公司主体管理中的门店分公司 ID")
    private Long companyId;

    @NotBlank(message = "请设置业务员端登录密码")
    @Size(min = 6, max = 20, message = "登录密码长度必须在6到20位之间")
    @Schema(description = "审核、签约完成后登录业务员端使用的密码")
    private String password;
}
