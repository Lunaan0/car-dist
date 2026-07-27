package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 售后人员确认道路救援完工时的请求参数。 */
@Data
public class AfterSaleRescueCompleteDTO {
    @NotNull(message = "救援订单不能为空")
    private Long rescueOrderId;

    @Size(max = 500, message = "完工说明不能超过500个字符")
    private String content;
}
