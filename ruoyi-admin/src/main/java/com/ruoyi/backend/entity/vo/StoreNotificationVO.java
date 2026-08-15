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
    /** 服务端业务幂等键，供 App 从消息详情跳转到对应订单、客户、工单或提现记录。 */
    private String outId;
    private Boolean appPushSuccess;
    private String dispatchStatus;
    private LocalDateTime createTime;
    private Boolean read;
}
