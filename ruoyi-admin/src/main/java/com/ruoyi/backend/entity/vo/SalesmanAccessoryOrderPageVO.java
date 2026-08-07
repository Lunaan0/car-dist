package com.ruoyi.backend.entity.vo;

import lombok.Builder;
import lombok.Data;

import java.util.Collections;
import java.util.List;

/** 业务员配件订单分页及图片四所需的顶部统计原始数据。 */
@Data
@Builder
public class SalesmanAccessoryOrderPageVO {

    @Builder.Default
    private List<SalesmanAccessoryOrderVO> records = Collections.emptyList();
    private Long total;
    private Long pages;
    private Long current;
    private Long size;
    private Long todayOrderCount;
    private Long todayCommissionCents;
    private Long monthCommissionCents;
}
