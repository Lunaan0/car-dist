package com.ruoyi.backend.entity.domain;
import com.baomidou.mybatisplus.annotation.*;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.time.LocalDate;
/** 出险记录与保单关联，理赔金额在结案前可为空。 */
@Data @EqualsAndHashCode(callSuper = true) @TableName("car_insurance_claim")
public class CarInsuranceClaim extends BaseEntity { @TableId(value="id", type=IdType.AUTO) private Long id; private Long policyId; private String claimNo; private LocalDate accidentDate; private String status; private Long claimAmountCents; private String description; }
