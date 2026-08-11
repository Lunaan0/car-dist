package com.ruoyi.backend.entity.vo;

import com.ruoyi.backend.entity.domain.DistSalesLead;
import com.ruoyi.backend.entity.domain.DistSalesLeadFollowLog;
import com.ruoyi.backend.entity.domain.DistSalesLeadPlan;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** 线索详情原始业务数据，不包含页面展示文案。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SalesLeadDetailVO {
    private DistSalesLead lead;
    private List<DistSalesLeadPlan> plans;
    private List<DistSalesLeadFollowLog> followLogs;
    private List<SalesLeadOrderVO> orders;
}
