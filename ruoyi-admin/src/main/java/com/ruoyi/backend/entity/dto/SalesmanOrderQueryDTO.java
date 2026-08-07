package com.ruoyi.backend.entity.dto;

import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.enums.AccessoryOrderStatus;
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
     * 配件订单状态，编码与车主 App 及后台订单中心保持一致：
     * 0 待付款、1 已付款、2 已发货、3 已完成、4 已取消。
     */
    private AccessoryOrderStatus accessoryOrderStatus;
}
