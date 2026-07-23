package com.ruoyi.backend.entity.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 门店人员管理页顶部的实时概览数据。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AppStoreEmployeeOverviewVO {

    /** 当前门店未停用且在岗的销售人员数。 */
    private Integer activeEmployeeCount;

    /** 当前仍持有有效 App 会话的在岗销售人员数。 */
    private Integer onlineEmployeeCount;

    /** 本自然月内创建、未取消的购车订单数。 */
    private Integer monthlyOrderCount;

    /** 本自然周内计划执行且尚未完成或取消的线索跟进任务数。 */
    private Integer weeklyTaskCount;
}
