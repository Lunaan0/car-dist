package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class DistUserEmployeeUpdateDTO {

    @NotNull(message = "用户ID不能为空")
    private Long id;

    @NotNull(message = "正式员工标记不能为空")
    private Boolean isStoreEmployee;
}
