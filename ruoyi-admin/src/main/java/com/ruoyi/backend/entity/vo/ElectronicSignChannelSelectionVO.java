package com.ruoyi.backend.entity.vo;

import lombok.Builder;
import lombok.Data;

/** App 签署会话只暴露安全展示字段，绝不返回企宗流程标识和签署人原始资料。 */
@Data
@Builder
public class ElectronicSignChannelSelectionVO {
    private String mode;
    private String providerCode;
    private String providerName;
    private Integer channelVersion;
    private String remoteStage;
    private String message;
    private Boolean actionEnabled;
}
