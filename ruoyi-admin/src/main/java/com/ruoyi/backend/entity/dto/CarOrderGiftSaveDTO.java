package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 订单礼品新增或待发放记录修改参数。 */
@Data
public class CarOrderGiftSaveDTO {
    private Long id;

    @NotNull(message = "购车订单不能为空")
    private Long orderId;

    @NotNull(message = "礼品不能为空")
    private Long giftId;

    @NotNull(message = "赠送数量不能为空")
    @Min(value = 1, message = "赠送数量必须大于0")
    @Max(value = 9999, message = "赠送数量不能超过9999")
    private Integer quantity;

    @Size(max = 500, message = "备注不能超过500个字符")
    private String remark;
}
