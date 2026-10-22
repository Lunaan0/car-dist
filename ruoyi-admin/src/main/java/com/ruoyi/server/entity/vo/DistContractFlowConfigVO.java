package com.ruoyi.server.entity.vo;

import com.ruoyi.server.entity.domain.DistContractFlowConfig;
import com.ruoyi.server.entity.domain.DistContractFlowParticipant;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** 历史流程配置只读详情。 */
@Data
public class DistContractFlowConfigVO {
    private DistContractFlowConfig config;
    private List<DistContractFlowParticipant> participants = new ArrayList<>();
}
