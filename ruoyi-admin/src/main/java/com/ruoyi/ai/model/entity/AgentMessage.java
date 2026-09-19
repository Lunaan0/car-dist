package com.ruoyi.ai.model.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.util.Date;

/** AI 客服单条消息记录，保存完整正文而非流式增量。 */
@Data
@TableName("agent_message")
public class AgentMessage {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String conversationId;

    private Long userId;

    /** 消息角色：user 或 assistant。 */
    private String role;

    private String content;

    /** 消息状态：pending、completed、failed 或 cancelled。 */
    private String messageStatus;

    @TableField(fill = FieldFill.INSERT)
    private Date createTime;
}
