package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 企宗模板填写控件与合同业务快照字段的安全白名单映射。 */
@Data
@TableName("dist_contract_flow_field_mapping")
public class DistContractFlowFieldMapping {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long flowConfigId;
    /** 企宗电子签模板填写控件 ID，例如 ComponentId_21。 */
    private String componentId;
    private String sourceKey;
    private String valueType;
    private String transformType;
    private Boolean required;
    private String defaultValue;
    private Boolean enabled;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
