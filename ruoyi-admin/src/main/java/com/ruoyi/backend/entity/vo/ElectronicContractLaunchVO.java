package com.ruoyi.backend.entity.vo;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/** 移交给电子签提供方签署页的 App 交接信息。 */
@Data
@Builder
public class ElectronicContractLaunchVO {
    private Long recordId;
    /** QIZONG_H5 / PROVIDER_H5 / SIMULATION / PREPARING / COMPLETED / BLOCKED。 */
    private String mode;
    private String providerCode;
    private String providerName;
    private Integer channelVersion;
    private String remoteStage;
    private String message;
    private Boolean actionEnabled;
    private String providerFlowId;
    private String signUrl;
    private LocalDateTime expireAt;
    private String contractStatus;
}
