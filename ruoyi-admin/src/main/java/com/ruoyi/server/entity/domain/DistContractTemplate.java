package com.ruoyi.server.entity.domain;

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
    /** 模板中企业签署方的供应商无关角色键；仅在适配层转换为供应商字段。 */
    private String organizationRoleKey;
    /** 模板中个人签署方的供应商无关角色键。 */
    private String personRoleKey;
    /** 分公司经营协议的乙方企业角色键；其他合同类型可为空。 */
    private String counterpartyOrganizationRoleKey;
    /** province/city/district；为空表示通用模板。 */
    private String applicableCompanyType;
    private String providerCode;
    private String enabled;

    /** 允许作为本模板签约甲方的系统公司主体 ID 列表，不直接落模板主表。 */
    @TableField(exist = false)
    private List<Long> signingCompanyIds;

    /** 不落在模板主表中的业务字段映射，供后台编辑和合同快照使用。 */
    @TableField(exist = false)
    private List<DistContractTemplateFieldMapping> fieldMappings;
}
