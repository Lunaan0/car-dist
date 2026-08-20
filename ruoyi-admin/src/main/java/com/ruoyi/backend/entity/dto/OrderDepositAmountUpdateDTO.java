package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 后台确认的新车订单定金。
 *
 * <p>金额只接受整数分，避免元单位小数在接口边界参与计算。订单编号由 URL 路径传入，
 * 不允许客户端在请求体中替换目标订单。</p>
 */
@Data
public class OrderDepositAmountUpdateDTO {

    /** 由控制器根据路径参数写入，防止请求体越权指定其他订单。 */
    private Long id;

    @NotNull(message = "定金金额不能为空")
    @Min(value = 1, message = "定金金额必须大于0")
    private Long depositAmountCents;
}
