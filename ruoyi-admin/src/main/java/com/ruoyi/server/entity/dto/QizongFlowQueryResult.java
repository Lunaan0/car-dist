package com.ruoyi.server.entity.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** 企宗按 FlowId 查询得到的合同现状，仅供服务端对账和补录使用。 */
@Data
public class QizongFlowQueryResult {
    private String flowId;
    private String flowName;
    private String flowStatus;
    private String flowMessage;
    private String applicationId;
    private String proxyOrganizationOpenId;
    private String customerData;
    private Long createdAt;
    private String requestId;
    private List<ElectronicContractParticipantCallbackDTO> participants = new ArrayList<>();
}
