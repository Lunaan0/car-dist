package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/** App 用户意见反馈及后台处理记录。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_app_feedback")
public class DistAppFeedback extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO) private Long id;
    private Long userId;
    private String username;
    private String roleType;
    private Long storeId;
    private String storeName;
    private String category;
    private String content;
    private String contact;
    /** JSON 字符串数组，仅保存当前用户 feedback 目录中的对象键。 */
    private String attachmentObjectKeys;
    private String status;
    private String handler;
    private String handleReply;
    private LocalDateTime handledAt;
}
