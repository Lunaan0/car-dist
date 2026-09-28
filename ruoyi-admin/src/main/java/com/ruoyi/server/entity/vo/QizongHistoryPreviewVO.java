package com.ruoyi.server.entity.vo;

import lombok.Data;

import java.util.List;

/** 管理员确认 FlowId 与本地订单关联前看到的企宗合同摘要。 */
@Data
public class QizongHistoryPreviewVO {
    private String flowId;
    private String flowName;
    private String flowStatus;
    private String flowMessage;
    private String orderNo;
    private boolean alreadyImported;
    private Long existingRecordId;
    private List<QizongHistoryParticipantPreviewVO> participants;
}
