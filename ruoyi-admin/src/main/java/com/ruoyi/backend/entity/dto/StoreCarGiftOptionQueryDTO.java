package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

/** 门店礼品目录分页查询参数。 */
@Data
public class StoreCarGiftOptionQueryDTO {
    private String keyword;
    private Integer pageNum;

    @Min(value = 1, message = "每页条数必须大于0")
    @Max(value = 50, message = "每页条数不能超过50")
    private Integer pageSize;
}
