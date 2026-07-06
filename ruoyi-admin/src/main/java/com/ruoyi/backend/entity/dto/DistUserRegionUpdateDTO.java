package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class DistUserRegionUpdateDTO {

    @NotNull(message = "用户ID不能为空")
    private Long id;

    private String provinceName;

    private String cityName;

    private String districtName;

    private Boolean cascadeToChildren;

    private String remark;
}
