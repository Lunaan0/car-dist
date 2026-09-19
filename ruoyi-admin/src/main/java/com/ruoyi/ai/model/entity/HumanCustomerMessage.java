package com.ruoyi.ai.model.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.util.Date;

/** 人工客服消息。客户端消息 ID 用于处理重连重发。 */
@Data
@TableName("agent_human_message")
public class HumanCustomerMessage {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String sessionId;

    /** owner、salesman 或 system。 */
    private String senderType;

    private Long senderUserId;

    private String content;

    /** text 或 system。 */
    private String messageType;

    private String clientMessageId;

    @TableField(fill = FieldFill.INSERT)
    private Date createTime;
}
