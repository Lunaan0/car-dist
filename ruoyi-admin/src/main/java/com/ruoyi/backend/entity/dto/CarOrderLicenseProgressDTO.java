package com.ruoyi.backend.entity.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

/** 牌证节点推进与车管所受理信息登记。 */
@Data
public class CarOrderLicenseProgressDTO {
    @NotNull(message = "上牌工单ID不能为空")
    private Long licenseId;
    @NotBlank(message = "上牌状态不能为空")
    private String licenseStatus;
    @NotBlank(message = "车管所受理号不能为空")
    @Size(max = 64, message = "车管所受理号不能超过64个字符")
    private String acceptanceNo;
    @NotBlank(message = "受理凭证OSS对象键不能为空")
    @Size(max = 512, message = "受理凭证对象键不能超过512个字符")
    private String acceptanceVoucherObjectKey;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime expectedFinishTime;
    private String remark;
}
