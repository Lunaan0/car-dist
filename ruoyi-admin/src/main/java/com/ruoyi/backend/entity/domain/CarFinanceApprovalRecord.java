package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 不可覆盖的金融状态流转审计记录。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("car_finance_approval_record")
public class CarFinanceApprovalRecord extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long financeCaseId;
    private String fromStatus;
    private String toStatus;
    private String actionRemark;
    private String operatorName;
}
