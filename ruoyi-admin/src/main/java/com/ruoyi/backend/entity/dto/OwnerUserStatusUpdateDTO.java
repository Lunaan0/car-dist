package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 车主账号启停参数。 */
@Data
public class OwnerUserStatusUpdateDTO {
    @NotNull(message = "车主用户ID不能为空")
    private Long id;

    @NotNull(message = "账号状态不能为空")
    private Boolean status;

    private String remark;
}
