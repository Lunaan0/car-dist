package com.ruoyi.extend.qizong.entity;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 管理员创建企宗测试三方合同的固定参数，不允许客户端指定模板、角色键或链接。 */
@Data
public class QizongTestContractCreateDTO {
    @NotNull(message = "总公司 ID 不能为空")
    private Long partyACompanyId;
    @NotNull(message = "分公司 ID 不能为空")
    private Long partyBCompanyId;
    @NotBlank(message = "个人签署人姓名不能为空")
    private String signerName;
    @NotBlank(message = "个人签署人手机号不能为空")
    private String signerMobile;
    @NotBlank(message = "个人签署人身份证号不能为空")
    private String signerIdCardNo;
}
