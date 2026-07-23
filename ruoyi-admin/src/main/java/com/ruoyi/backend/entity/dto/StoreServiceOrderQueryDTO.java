package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

/**
 * 门店订单中心服务类订单查询条件。
 *
 * <p>上门服务和救援保留各自数据库原始状态编码，避免接口层将不同业务的状态强行映射为同一枚举，
 * 前端可按所属页签解释状态；关键词匹配订单号、联系人及服务摘要。</p>
 */
@Data
public class StoreServiceOrderQueryDTO {

    @Min(value = 1, message = "页码必须大于 0")
    private Integer pageNum = 1;

    @Min(value = 1, message = "每页数量必须大于 0")
    @Max(value = 50, message = "每页数量不能超过 50")
    private Integer pageSize = 10;

    private String keyword;

    /** 上门服务、救援或售后工单各自的原始状态编码。 */
    private String orderStatus;
}
