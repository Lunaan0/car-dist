package com.ruoyi.server.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 企宗历史流程导入确认界面中的签署方摘要，不返回身份证号或手机号原文。 */
@Data
public class QizongHistoryParticipantPreviewVO {
    private String participantType;
    private String participantRoleName;
    private String participantName;
    private String participantMobileMasked;
    private String signStatus;
    private LocalDateTime signedAt;
}
