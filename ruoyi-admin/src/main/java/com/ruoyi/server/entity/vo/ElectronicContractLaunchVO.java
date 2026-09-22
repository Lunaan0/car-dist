package com.ruoyi.server.entity.vo;

import lombok.Builder;
import lombok.Data;

/** 移交给电子签提供方微信小程序的 App 交接信息。 */
@Data
@Builder
public class ElectronicContractLaunchVO {
    private Long recordId;
    /** QIZONG_MINIPROGRAM / SIMULATION / PREPARING / COMPLETED / BLOCKED。 */
    private String mode;
    private String providerCode;
    private String providerName;
    private Integer channelVersion;
    private String remoteStage;
    private String message;
    private Boolean actionEnabled;
    private String providerFlowId;
    private ElectronicContractMiniProgramVO miniProgram;
    private String contractStatus;
}
