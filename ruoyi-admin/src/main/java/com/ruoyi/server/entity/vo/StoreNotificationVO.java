package com.ruoyi.server.entity.vo;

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
    /** 与其他三个端一致，业务主键仅作跳转入口，目标接口继续核验本人权限。 */
    private String businessTargetType;
    private Long businessOrderId;
    private Boolean appPushSuccess;
    private String dispatchStatus;
    private LocalDateTime createTime;
    private Boolean read;
}
