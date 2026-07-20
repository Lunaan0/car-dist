package com.ruoyi.backend.entity.vo;

import com.ruoyi.backend.entity.domain.CarOrderFlowLog;
import lombok.Data;

import java.util.Collections;
import java.util.List;

/** 业务员端购车订单详情；流程直接复用已有订单流程日志。 */
@Data
public class SalesmanCarOrderDetailVO {
    private SalesmanCarOrderVO order;
    private List<CarOrderFlowLog> flowLogs = Collections.emptyList();
}
