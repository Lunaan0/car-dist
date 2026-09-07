package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * 保险方案目录。
 *
 * <p>方案保障配置由 coverageConfigJson 保存，当前数据库没有独立的产品保障关联表，
 * 因而不再声明 car_insurance_product_coverage 的实体映射。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("car_insurance_product")
public class CarInsuranceProduct extends BaseEntity {

    /** 保险产品主键。 */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 承保保险公司名称。 */
    private String insurerName;

    /** 保险产品或方案名称。 */
    private String productName;

    /** 产品所属险种类型。 */
    private String insuranceType;

    /** 保障内容摘要，用于产品列表和快速展示。 */
    private String coverageContent;

    /** 保障小项、保费和基础险默认规则的原始 JSON 配置。 */
    private String coverageConfigJson;

    /** 免赔额、免赔率等免赔责任约定。 */
    private String deductibleClause;

    /** 建议保费，单位为分。 */
    private Long suggestedPremiumCents;

    /** 保险业务实际成本默认值，单位为分；保单建档时会冻结为成本快照。 */
    private Long defaultCostCents;

    /** 产品状态，默认使用 enabled。 */
    private String status;

    /** 页面回显使用，不对应产品表字段。 */
    @TableField(exist = false)
    private List<Long> coverageItemIds;

    /** 页面列表展示使用，不对应产品表字段。 */
    @TableField(exist = false)
    private List<String> coverageItemNames;
}
