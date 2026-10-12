package com.ruoyi.server.entity.domain;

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
    /** 实际下单/履约门店；组织分佣节点的受益门店分别保存在 attributionJson。 */
    private Long storeId;
    /** 订单归因模式。代理直推使用履约门店的区域链路，但不计入推广代理原辖区团队业绩。 */
    private String attributionMode;
    /** 个人直推奖励受益人，与省市区门店组织归属独立冻结。 */
    private Long directPromoterUserId;
    /** 下单时冻结的个人推广人角色。 */
    private String directPromoterRoleSnapshot;
    private String ruleVersion;
    /** 下单时冻结的新车计佣模式：fixed、percentage 或 review_required。 */
    private String commissionMode;
    /** 新车固定分佣金额快照；非新车业务为 null。 */
    private String fixedCommissionRuleJson;
    private String attributionJson;
}
