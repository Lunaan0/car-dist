package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 门店升级代理申请的预创建账号参数；角色、区域和上级均以申请事实为准。 */
@Data
public class StoreAgentUpgradeAgentAccountDTO {
    @NotNull(message = "分公司主体不能为空")
    private Long companyId;

    @NotBlank(message = "账号名称不能为空")
    private String username;

    private String realName;
    private String phone;
    private String password;
}
