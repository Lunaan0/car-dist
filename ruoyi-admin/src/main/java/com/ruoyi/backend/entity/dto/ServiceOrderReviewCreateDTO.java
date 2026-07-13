package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** App 服务订单评价提交参数。图片字段由订单表预留，当前版本不开放上传。 */
@Data
public class ServiceOrderReviewCreateDTO {

    @NotNull(message = "评分不能为空")
    @Min(value = 1, message = "评分范围为 1 到 5")
    @Max(value = 5, message = "评分范围为 1 到 5")
    private Integer score;

    @Size(max = 500, message = "评价内容不能超过 500 个字符")
    private String content;
}
