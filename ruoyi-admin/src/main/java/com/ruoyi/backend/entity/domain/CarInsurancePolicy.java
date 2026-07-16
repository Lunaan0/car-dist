package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.time.LocalDate;

/** 已成交或录入中的保单台账，方案名称保留快照以保证历史数据可追溯。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("car_insurance_policy")
public class CarInsurancePolicy extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO) private Long id;
    private Long orderId; private Long productId; private String policyNo; private String insurerName; private String productName;
    private String insuranceType; private String status; private LocalDate effectiveDate; private LocalDate expiryDate;
    private Long premiumCents; private Long commissionCents; private Long handlerSysUserId;
}
