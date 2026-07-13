package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;

/** 牌证节点推进与车管所受理信息登记。 */
@Data
public class CarOrderLicenseProgressDTO {
    @NotNull(message = "上牌工单ID不能为空")
    private Long licenseId;
    @NotBlank(message = "上牌状态不能为空")
    private String licenseStatus;
    private String acceptanceNo;
    private String acceptanceVoucherUrl;
    private LocalDateTime expectedFinishTime;
    private String remark;
}
