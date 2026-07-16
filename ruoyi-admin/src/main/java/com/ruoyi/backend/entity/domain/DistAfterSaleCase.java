package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/** 统一售后案件。维保、救援和配件订单仍是执行单，本表负责跨业务处理闭环。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_after_sale_case")
public class DistAfterSaleCase extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String caseNo;
    private String caseType;
    private String sourceOrderType;
    private Long sourceOrderId;
    private Long carOrderId;
    private Long userId;
    private String title;
    private String content;
    private String priority;
    private String caseStatus;
    private Long handlerSysUserId;
    private String handlerName;
    private LocalDateTime slaDueTime;
    private LocalDateTime closedTime;
}
