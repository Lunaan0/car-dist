package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Schema(description = "门店端通知原始数据")
public class StoreNotificationVO {

    private Long id;
    private String sceneCode;
    private String sceneName;
    private String appPushTitle;
    private String appPushContent;
    private Boolean appPushSuccess;
    private String dispatchStatus;
    private LocalDateTime createTime;
    private Boolean read;
}
