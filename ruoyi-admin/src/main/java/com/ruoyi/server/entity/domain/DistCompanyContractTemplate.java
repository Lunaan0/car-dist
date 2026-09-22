package com.ruoyi.server.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 企业主体与合同模板的显式关联。
 *
 * <p>模板流程只在企宗维护；本表只决定哪个系统主体可以使用哪个模板。当前所有新合同
 * 都关联集团总部，保留本表是为了未来增加“集团 + 子公司”签约主体时不改合同主表语义。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_company_contract_template")
public class DistCompanyContractTemplate extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long companyId;
    private Long templateId;
    private String templateKey;
    /** 1 启用；同一主体 + 合同类型只能存在一条启用关联。 */
    private String enabled;
}
