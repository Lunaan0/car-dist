package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class DistUserStatusUpdateDTO {

    @NotNull(message = "用户ID不能为空")
    private Long id;

    @NotNull(message = "账号状态不能为空")
    private Boolean status;

    @NotBlank(message = "在岗状态不能为空")
    private String jobStatus;

    private String remark;
}
