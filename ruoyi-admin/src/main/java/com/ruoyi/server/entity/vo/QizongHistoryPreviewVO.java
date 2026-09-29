package com.ruoyi.server.entity.vo;

import lombok.Data;

import java.util.List;

/** 管理员登记企宗历史流程前看到的远端合同摘要。 */
@Data
public class QizongHistoryPreviewVO {
    private String flowId;
    private String flowName;
    private String flowStatus;
    private String flowMessage;
    private String contractType;
    private Long companyId;
    private String companyName;
    private boolean alreadyImported;
    private Long existingRecordId;
    private List<QizongHistoryParticipantPreviewVO> participants;
}
