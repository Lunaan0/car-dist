package com.ruoyi.agent.model.vo;

import java.util.Date;

/** 人工客服消息原始数据，展示文案和时间格式由前端负责。 */
public record HumanCustomerMessageVo(
    Long id,
    String sessionId,
    String senderType,
    Long senderUserId,
    String content,
    String messageType,
    Date createTime
) {
}
