package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;

/** 后台反馈列表与详情展示模型。 */
@Data
public class AppFeedbackVO {
    private Long id;
    private Long userId;
    private String username;
    private String roleType;
    private Long storeId;
    private String storeName;
    private String category;
    private String content;
    private String contact;
    private List<String> attachmentObjectKeys;
    private List<String> attachmentUrls;
    private String status;
    private String handler;
    private String handleReply;
    private LocalDateTime handledAt;
    private Date createTime;
}
