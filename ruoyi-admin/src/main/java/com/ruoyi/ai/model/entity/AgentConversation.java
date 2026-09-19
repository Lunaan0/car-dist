package com.ruoyi.ai.model.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.Date;

/** AI 客服会话主记录。 */
@Data
@TableName("agent_conversation")
public class AgentConversation {

    /** UUID 会话标识，由服务端创建后返回给客户端续聊。 */
    @TableId(type = IdType.INPUT)
    private String id;

    /** 会话所属的 App 分销用户。 */
    private Long userId;

    /** 使用首条问题生成的会话摘要。 */
    private String title;

    /** 已离开短期上下文窗口的历史摘要，只保存影响后续回答的长期记忆。 */
    private String memorySummary;

    /** 已被压缩进 memorySummary 的最后一条消息 ID。 */
    private Long summaryMessageId;

    /** 会话状态：active 或 closed。 */
    private String status;

    /** 最近一次消息时间，用于会话列表倒序展示。 */
    private LocalDateTime lastMessageAt;

    @TableField(fill = FieldFill.INSERT)
    private Date createTime;

    @TableField(fill = FieldFill.UPDATE)
    private Date updateTime;
}
