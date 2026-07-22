package com.ruoyi.backend.entity.dto;

import lombok.Data;

/**
 * 业务员端待跟进来源的分页条件。
 *
 * <p>金融档案、保单和售后案件分别保留各自原始日期，接口不计算重复还款日、到期倒计时或提醒优先级。</p>
 */
@Data
public class SalesmanAfterSaleReminderQueryDTO {

    private Integer pageNum;

    private Integer pageSize;
}
