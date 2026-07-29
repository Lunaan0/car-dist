package com.ruoyi.backend.entity.vo;

import lombok.Data;

/**
 * 售后部工作台原始待办统计。
 *
 * <p>所有计数均基于当前登录人员可见的售后案件，前端只负责展示和跳转，
 * 不在前端重新汇总，避免部门主管与专员看到的数量口径不一致。</p>
 */
@Data
public class AfterSaleWorkbenchVO {
    private Long pendingCount;
    private Long processingCount;
    private Long waitingCustomerCount;
    private Long overdueCount;
    private Long complaintCount;

    /** 维保执行完成后，等待客户确认或评价的案件数。 */
    private Long maintenanceFollowupCount;

    /** 救援执行完成后，等待客户确认或评价的案件数。 */
    private Long rescueFollowupCount;

    /** 配件履约相关且尚未关闭的售后案件数。 */
    private Long accessoryFulfillmentCount;

    /** 距离下次建议保养不超过 1000 公里的车辆数量。 */
    private Long maintenanceReminderCount;
}
