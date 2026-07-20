package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** App 用户完成充电后的订单评价。 */
@Data
public class ChargingOrderReviewDTO {
    @NotNull(message = "评分不能为空") @Min(value = 1, message = "评分最低为 1 分") @Max(value = 5, message = "评分最高为 5 分")
    private Integer score;
    private String content;
}
