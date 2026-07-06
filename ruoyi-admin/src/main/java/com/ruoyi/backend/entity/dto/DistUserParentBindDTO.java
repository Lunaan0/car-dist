package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class DistUserParentBindDTO {

    @NotNull(message = "用户ID不能为空")
    private Long id;

    private Long parentId;

    private String remark;
}
