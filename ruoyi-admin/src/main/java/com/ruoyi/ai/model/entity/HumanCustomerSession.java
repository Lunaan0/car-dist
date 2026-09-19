package com.ruoyi.ai.model.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.Date;

/** 人工客服会话主记录，与 AI 对话历史分开保存。 */
@Data
@TableName("agent_human_session")
public class HumanCustomerSession {

    @TableId
    private String id;

    /** 触发本次转接的 AI 会话，可为空，支持用户直接发起人工咨询。 */
    private String aiConversationId;

    private Long ownerUserId;

    /** 未分配时为空；业务员接入公共队列后才写入。 */
    private Long salesmanUserId;

    /** 首次解析出的专属业务员快照；超时被其他业务员接入后仍保留用于审计。 */
    private Long originalSalesmanUserId;

    private Long storeId;

    /** waiting、assigned、chatting、closed 或 timeout。 */
    private String status;

    private LocalDateTime lastMessageAt;

    private LocalDateTime assignedAt;

    private LocalDateTime closedAt;

    @TableField(fill = FieldFill.INSERT)
    private Date createTime;

    @TableField(fill = FieldFill.UPDATE)
    private Date updateTime;
}
