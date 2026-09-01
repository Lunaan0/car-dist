package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 后台审核门店线下签约证明的请求参数。 */
@Data
public class DistStoreContractProofAuditDTO {

    /** 前端详情页读取到的证明版本，用于阻止审核旧附件。 */
    @NotNull(message = "签约证明版本不能为空")
    private Integer proofVersion;

    /** approved 审核通过，rejected 审核驳回。 */
    @NotBlank(message = "审核结果不能为空")
    @Pattern(regexp = "approved|rejected", message = "审核结果仅支持通过或驳回")
    private String result;

    /** 通过意见可选；驳回原因由服务端按结果强制校验。 */
    @Size(max = 500, message = "审核意见不能超过500个字符")
    private String remark;
}
