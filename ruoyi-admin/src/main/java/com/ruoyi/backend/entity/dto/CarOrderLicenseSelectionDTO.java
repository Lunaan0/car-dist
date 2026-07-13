package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;

/** 车牌选号登记。 */
@Data
public class CarOrderLicenseSelectionDTO {
    @NotNull(message = "上牌工单ID不能为空")
    private Long licenseId;
    @NotBlank(message = "最终车牌号不能为空")
    private String plateNo;
    private String selectionMode;
    private LocalDateTime selectionTime;
}
