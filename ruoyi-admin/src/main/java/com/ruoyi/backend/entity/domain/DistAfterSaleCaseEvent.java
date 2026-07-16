package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 售后案件不可覆盖的处理时间线。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_after_sale_case_event")
public class DistAfterSaleCaseEvent extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long caseId;
    private String eventType;
    private String fromStatus;
    private String toStatus;
    private String eventContent;
    private String operatorName;
}
