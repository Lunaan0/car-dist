package com.ruoyi.backend.entity.domain;
import com.baomidou.mybatisplus.annotation.*;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.time.LocalDate;
/** 续保跟进按时间追加，不覆盖客户历史联系过程。 */
@Data @EqualsAndHashCode(callSuper = true) @TableName("car_insurance_renewal_followup")
public class CarInsuranceRenewalFollowup extends BaseEntity { @TableId(value="id", type=IdType.AUTO) private Long id; private Long policyId; private LocalDate followupDate; private String followupStatus; private String followupContent; private LocalDate nextFollowupDate; private Long handlerSysUserId; }
