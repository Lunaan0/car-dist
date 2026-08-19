package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 五类业务创建时固化的六级收益归属快照。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_business_attribution_snapshot")
public class DistBusinessAttributionSnapshot extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String businessType;
    private String sourceType;
    private Long sourceId;
    private String sourceNo;
    private Long buyerUserId;
    private Long storeId;
    private String ruleVersion;
    /** 新车固定分佣金额快照；非新车业务为 null。 */
    private String fixedCommissionRuleJson;
    private String attributionJson;
}
