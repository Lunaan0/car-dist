package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Schema(description = "业务员通知原始数据")
public class SalesmanNotificationVO {

    private Long id;
    private String sceneCode;
    private String sceneName;
    private String appPushTitle;
    private String appPushContent;
    private String outId;
    private String businessTargetType;
    private Long businessOrderId;
    private Long appointmentChangeId;
    private String receiverRole;
    private String dispatchStatus;
    private LocalDateTime createTime;
    private Boolean read;
}
