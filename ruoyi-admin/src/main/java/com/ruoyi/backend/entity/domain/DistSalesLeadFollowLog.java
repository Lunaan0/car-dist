package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.backend.enums.SalesLeadFollowMethod;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/** 依据既有计划提交的意向客户跟进执行日志。 */
@Data
@EqualsAndHashCode(callSuper = false)
@TableName("dist_sales_lead_follow_log")
public class DistSalesLeadFollowLog extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long leadId;
    /** 直接记录实际跟进时为空；执行既有跟进计划时保存对应计划 ID。 */
    private Long planId;
    private Long storeId;
    private Long salesmanId;
    private SalesLeadFollowMethod followMethod;
    private String followContent;
    private String followResult;
    private String attachmentUrls;
    private LocalDateTime followedAt;
}
