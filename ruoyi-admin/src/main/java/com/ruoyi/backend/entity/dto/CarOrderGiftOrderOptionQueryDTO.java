package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

/** 礼品登记时的可选购车订单查询参数。 */
@Data
public class CarOrderGiftOrderOptionQueryDTO {
    private String keyword;

    @Min(value = 1, message = "查询数量不能小于1")
    @Max(value = 100, message = "查询数量不能超过100")
    private Integer limit;
}
