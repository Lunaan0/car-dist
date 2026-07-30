package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 微信广告位管理端读取对象。 */
@Data
public class DistWechatAdSlotVO {

    private Long id;
    private String slotCode;
    private String slotName;
    private String pageCode;
    private String componentType;
    private String unitId;
    private String adType;
    private Integer adIntervals;
    private String status;
    private String lastRuntimeStatus;
    private String lastErrorCode;
    private String lastErrorMessage;
    private LocalDateTime lastRuntimeTime;
    private String remark;
    private String createBy;
    private LocalDateTime createTime;
    private String updateBy;
    private LocalDateTime updateTime;
}
