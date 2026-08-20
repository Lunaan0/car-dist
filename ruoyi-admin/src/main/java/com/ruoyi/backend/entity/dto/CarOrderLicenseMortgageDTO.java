package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 贷款车抵押任务进度登记。 */
@Data
public class CarOrderLicenseMortgageDTO {
    @NotNull(message = "上牌工单ID不能为空")
    private Long licenseId;
    private String bankName;
    private String mortgageStatus;
    private String mortgageCertificateObjectKey;
    private Boolean greenBookSubmittedToBank;
    @Size(max = 500, message = "办理备注不能超过500字")
    private String remark;
}
