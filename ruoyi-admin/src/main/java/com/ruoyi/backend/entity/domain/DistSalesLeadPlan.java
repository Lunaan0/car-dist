package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.backend.enums.SalesLeadFollowMethod;
import com.ruoyi.backend.enums.SalesLeadPlanStatus;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/** 业务员制定的意向客户跟进计划。 */
@Data
@EqualsAndHashCode(callSuper = false)
@TableName("dist_sales_lead_plan")
public class DistSalesLeadPlan extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long leadId;
    private Long storeId;
    private Long salesmanId;
    private LocalDateTime plannedAt;
    private SalesLeadFollowMethod followMethod;
    private String planContent;
    private SalesLeadPlanStatus planStatus;
    private LocalDateTime completedAt;
    private String cancelledReason;
}
