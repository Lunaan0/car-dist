package com.ruoyi.backend.entity.vo;

import com.ruoyi.backend.enums.SalesLeadFollowMethod;
import com.ruoyi.backend.enums.SalesLeadPlanStatus;
import com.ruoyi.backend.enums.SalesLeadStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 跟进台账列表的原始业务数据。
 *
 * <p>仅包含计划本身和定位客户所需字段，不返回门店、业务员、审计字段或页面展示文案。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SalesLeadLedgerVO {

    private Long planId;
    private Long leadId;
    private String customerName;
    private String customerPhone;
    private String desiredCarModelName;
    private SalesLeadStatus leadStatus;
    private LocalDateTime plannedAt;
    private SalesLeadFollowMethod followMethod;
    private String planContent;
    private SalesLeadPlanStatus planStatus;
    private LocalDateTime completedAt;
}
