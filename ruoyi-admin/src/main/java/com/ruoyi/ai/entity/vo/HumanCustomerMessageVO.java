package com.ruoyi.ai.entity.vo;

import java.util.Date;

/** 人工客服消息原始数据，展示文案和时间格式由前端负责。 */
public record HumanCustomerMessageVO(
    Long id,
    String sessionId,
    String senderType,
    Long senderUserId,
    String content,
    String messageType,
    Date createTime
) {
}
