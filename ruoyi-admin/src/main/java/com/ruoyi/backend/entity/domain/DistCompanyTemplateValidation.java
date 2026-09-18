package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/** 公司主体与单个企宗合同模板的联机校验结果。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_company_template_validation")
public class DistCompanyTemplateValidation extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long companyId;
    private Long templateId;
    /** PASSED、FAILED、STALE。停用模板不写入阻断性状态。 */
    private String validationStatus;
    private String validationMessage;
    private String subjectFingerprint;
    private String templateFingerprint;
    private LocalDateTime validatedAt;
}
