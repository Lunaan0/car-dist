package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.TableField;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/** 电子合同模板主数据，模板编号不再写入部署文件。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_contract_template")
public class DistContractTemplate extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String templateKey;
    private String templateName;
    private String templateCode;
    private String templateVersion;
    /** 腾讯模板中企业签署方的 RecipientId，用于绑定企业签章控件。 */
    private String organizationRecipientId;
    /** 腾讯模板中个人签署方的 RecipientId，用于绑定个人签名控件。 */
    private String personRecipientId;
    /** 分公司经营协议的乙方企业参与方 ID；其他合同类型可为空。 */
    private String counterpartyOrganizationRecipientId;
    /** province/city/district；为空表示通用模板。 */
    private String applicableCompanyType;
    private String providerCode;
    private String enabled;

    /** 不落在模板主表中的业务字段映射，供后台编辑和合同快照使用。 */
    @TableField(exist = false)
    private List<DistContractTemplateFieldMapping> fieldMappings;
}
