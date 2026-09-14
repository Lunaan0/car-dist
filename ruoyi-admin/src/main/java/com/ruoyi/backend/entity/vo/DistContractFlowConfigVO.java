package com.ruoyi.backend.entity.vo;

import com.ruoyi.backend.entity.domain.DistContractFlowConfig;
import com.ruoyi.backend.entity.domain.DistContractFlowFieldMapping;
import com.ruoyi.backend.entity.domain.DistContractFlowParticipant;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** 后台流程配置详情，包含参与方和字段映射。 */
@Data
public class DistContractFlowConfigVO {
    private DistContractFlowConfig config;
    private List<DistContractFlowParticipant> participants = new ArrayList<>();
    private List<DistContractFlowFieldMapping> fieldMappings = new ArrayList<>();
}
