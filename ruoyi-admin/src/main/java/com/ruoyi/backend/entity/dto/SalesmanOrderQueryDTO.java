package com.ruoyi.backend.entity.dto;

import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.enums.OrderStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

/** 业务员端门店订单分页筛选参数。 */
@Data
public class SalesmanOrderQueryDTO {

    @Min(value = 1, message = "页码必须大于 0")
    private Integer pageNum = 1;

    @Min(value = 1, message = "每页数量必须大于 0")
    @Max(value = 50, message = "每页数量不能超过 50")
    private Integer pageSize = 10;

    /** 订单号、客户姓名或手机号的关键字。 */
    private String keyword;

    /** 购车订单原始状态编码。 */
    private CarOrderStatus carOrderStatus;

    /**
     * 配件订单状态。复用公共订单状态枚举，接口参数仍按原始编码传递：
     * 0 待付款、1 处理中、2 已完成、3 已取消。
     */
    private OrderStatus accessoryOrderStatus;
}
